// Browser services for the Kotlin app: storage, microphone, playback and files.

// Kotlin can't receive a rejection with no reason, and browsers sometimes give none.
const storageError = (error) => error ?? new Error('Storage failed')

const database = new Promise((resolve, reject) => {
  const open = indexedDB.open('quick-pitch', 1)
  open.onupgradeneeded = () => open.result.createObjectStore('files')
  open.onsuccess = () => resolve(open.result)
  open.onerror = () => reject(storageError(open.error))
})
database.catch(() => {}) // Whoever uses it reports the problem.

async function files(mode, use) {
  const db = await database
  return new Promise((resolve, reject) => {
    const transaction = db.transaction('files', mode)
    const request = use(transaction.objectStore('files'))
    transaction.oncomplete = () => resolve(request.result)
    transaction.onabort = transaction.onerror = () => reject(storageError(transaction.error))
  })
}

export const listFiles = async (folder) => {
  const prefix = folder + '/'
  const keys = await files('readonly', (store) => store.getAllKeys(IDBKeyRange.bound(prefix, prefix + '\uffff')))
  return keys.map((key) => key.slice(prefix.length)).join('\n')
}
export const readText = async (key) => (await files('readonly', (store) => store.get(key))) ?? null
export const writeText = async (key, text) => { await files('readwrite', (store) => store.put(text, key)) }
export const deleteFile = async (key) => { await files('readwrite', (store) => store.delete(key)) }

// ---- Microphone -------------------------------------------------------------------------------------

const RATE = 16000
let engine = null
let model = null
let mic = null

// Starting the engine briefly blocks the page, so its code loads alongside the app instead of in the middle of an animation.
const loadEngine = () => (engine ??= import('vosk-browser').catch((error) => { engine = null; throw error }))
loadEngine().catch(() => {})

/** Loads the 41 MB speech model only when a pitch is coming up. */
export function prepareMic() {
  model ??= loadEngine()
    .then((module) => (module.createModel ?? module.default.createModel)(new URL('speech-model.tar.gz', document.baseURI).href, -1))
  return model.then(() => true, () => { model = null; return false })
}

// Runs off the main thread, so drawing never causes gaps in the audio.
const worklet = `registerProcessor('tap', class extends AudioWorkletProcessor {
  constructor() { super(); this.buffer = new Float32Array(Math.round(sampleRate / 10)); this.filled = 0 }
  process([input]) {
    const samples = input[0]
    if (samples) for (const sample of samples) {
      this.buffer[this.filled++] = sample
      if (this.filled === this.buffer.length) { this.port.postMessage(this.buffer.slice()); this.filled = 0 }
    }
    return true
  }
})`

/** Resolves to '' on success, or 'denied', 'missing' or 'model'. */
export async function startMic(audioKey, onLevel, onPartial, onResult) {
  let stream
  try {
    stream = await navigator.mediaDevices.getUserMedia({ audio: { channelCount: 1, echoCancellation: true, noiseSuppression: true } })
  } catch (error) {
    return error?.name === 'NotAllowedError' ? 'denied' : 'missing'
  }
  if (!(await prepareMic())) {
    stream.getTracks().forEach((track) => track.stop())
    return 'model'
  }
  try {
    await listen(stream, audioKey, onLevel, onPartial, onResult)
    return ''
  } catch (error) {
    console.error(error)
    stream.getTracks().forEach((track) => track.stop())
    return 'missing'
  }
}

/** 16 kHz is what the model wants. Firefox can't resample a microphone, so there the recogniser does it instead. */
function openContext(stream) {
  const small = new AudioContext({ sampleRate: RATE })
  try {
    return [small, small.createMediaStreamSource(stream)]
  } catch {
    small.close()
    const native = new AudioContext()
    return [native, native.createMediaStreamSource(stream)]
  }
}

async function listen(stream, audioKey, onLevel, onPartial, onResult) {
  const [context, source] = openContext(stream)
  const rate = context.sampleRate
  const url = URL.createObjectURL(new Blob([worklet], { type: 'text/javascript' }))
  await context.audioWorklet.addModule(url)
  URL.revokeObjectURL(url)

  const recognizer = new (await model).KaldiRecognizer(rate)
  recognizer.setWords(true)
  const state = { stream, context, rate, recognizer, audioKey, chunks: [], paused: false, last: null }
  recognizer.on('partialresult', (message) => onPartial(message.result.partial))
  recognizer.on('result', (message) => { onResult(JSON.stringify(message.result)); state.last?.() })

  const tap = new AudioWorkletNode(context, 'tap', { numberOfOutputs: 0 })
  tap.port.onmessage = ({ data }) => {
    if (state.paused || state.stopped) return
    const samples = new Int16Array(data.length)
    let sum = 0
    for (let i = 0; i < data.length; i++) {
      samples[i] = Math.max(-1, Math.min(1, data[i])) * 32767
      sum += data[i] * data[i]
    }
    if (audioKey) state.chunks.push(samples)
    onLevel(Math.sqrt(sum / data.length))
    recognizer.acceptWaveformFloat(data, rate)
  }
  source.connect(tap)
  mic = state
}

export const pauseMic = (paused) => { if (mic) mic.paused = paused }

export async function stopMic() {
  const state = mic
  if (!state) return
  mic = null
  state.stopped = true
  state.stream.getTracks().forEach((track) => track.stop())
  await state.context.close()
  // The last words come back from the worker as one more result.
  await new Promise((resolve) => {
    state.last = resolve
    state.recognizer.retrieveFinalResult()
    setTimeout(resolve, 3000)
  })
  state.recognizer.remove()
  if (state.audioKey && state.chunks.length) {
    await files('readwrite', (store) => store.put(new Blob([wavHeader(state.chunks, state.rate), ...state.chunks], { type: 'audio/wav' }), state.audioKey)).catch(() => {})
  }
}

function wavHeader(chunks, rate) {
  const bytes = chunks.reduce((total, chunk) => total + chunk.byteLength, 0)
  const view = new DataView(new ArrayBuffer(44))
  const text = (at, value) => [...value].forEach((c, i) => view.setUint8(at + i, c.charCodeAt(0)))
  text(0, 'RIFF'); view.setUint32(4, 36 + bytes, true); text(8, 'WAVEfmt '); view.setUint32(16, 16, true)
  view.setUint16(20, 1, true); view.setUint16(22, 1, true); view.setUint32(24, rate, true); view.setUint32(28, rate * 2, true)
  view.setUint16(32, 2, true); view.setUint16(34, 16, true); text(36, 'data'); view.setUint32(40, bytes, true)
  return view.buffer
}

// ---- Voice ------------------------------------------------------------------------------------------

let line = null // Chrome forgets an utterance nobody holds on to, and then never says that it ended.

/** Some browsers only list their voices a moment after they're first asked. */
async function englishVoice() {
  if (!speechSynthesis.getVoices().length) await new Promise((resolve) => {
    speechSynthesis.addEventListener('voiceschanged', resolve, { once: true })
    setTimeout(resolve, 1000)
  })
  // The others send the text away to be read, and go silent without a connection.
  return speechSynthesis.getVoices().find((voice) => voice.lang.startsWith('en') && voice.localService)
}

/** Resolves to true once the text has been said, or false if this browser has no voice for it. */
export async function speak(text) {
  if (!('speechSynthesis' in globalThis)) return false
  const voice = await englishVoice()
  if (!voice) return false
  return new Promise((resolve) => {
    line = new SpeechSynthesisUtterance(text)
    line.voice = voice
    line.lang = voice.lang
    line.onend = () => resolve(true)
    line.onerror = () => resolve(false)
    speechSynthesis.cancel()
    speechSynthesis.speak(line)
  })
}
export const hush = () => { globalThis.speechSynthesis?.cancel() }

// ---- Playback ---------------------------------------------------------------------------------------

let audio = null

export async function loadAudio(key) {
  releaseAudio()
  const blob = await files('readonly', (store) => store.get(key)).catch(() => null)
  if (!blob) return false
  audio = new Audio(URL.createObjectURL(blob))
  return true
}
export const playAudio = () => { audio?.play() }
export const pauseAudio = () => { audio?.pause() }
export const seekAudio = (seconds) => { if (audio) audio.currentTime = seconds }
export const audioPosition = () => audio?.currentTime ?? 0
export const audioPlaying = () => !!audio && !audio.ended
export function releaseAudio() {
  if (!audio) return
  audio.pause()
  URL.revokeObjectURL(audio.src)
  audio = null
}

// ---- Files, network, screen -------------------------------------------------------------------------

export function pickFile(accept, onPicked, onFailed) {
  const input = document.createElement('input')
  input.type = 'file'
  input.accept = accept
  input.onchange = async () => {
    const file = input.files[0]
    if (!file) return
    try { onPicked(file.name, new Uint8Array(await file.arrayBuffer())) } catch { onFailed() }
  }
  input.click()
}

export async function send(url, headers, body) {
  const post = body == null ? {} : { method: 'POST', body }
  const type = body == null ? {} : { 'Content-Type': 'application/json' }
  const reply = await fetch(url, { ...post, headers: { ...type, ...JSON.parse(headers) } })
  return reply.status + '\n' + (await reply.text())
}

/** Some browsers only allow this straight after a tap, and people can refuse. */
export async function readClipboard() {
  try { return await navigator.clipboard.readText() } catch { return null }
}

export const formatDate = (millis) => new Date(millis).toLocaleDateString(undefined, { dateStyle: 'medium' })

let lock = null
export async function keepAwake(on) {
  try {
    if (on) lock = await navigator.wakeLock?.request('screen')
    else { await lock?.release(); lock = null }
  } catch { /* Low battery or an old browser. The pitch goes on. */ }
}

/** Makes the browser's back button step back through the app before it leaves the page. */
export function onBrowserBack(goBack) {
  history.pushState(null, '')
  addEventListener('popstate', () => { if (goBack()) history.pushState(null, ''); else history.back() })
}

export const started = () => { document.getElementById('loading')?.remove() }
