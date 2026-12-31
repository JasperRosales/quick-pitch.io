@file:JsModule("./browser.mjs")
@file:OptIn(ExperimentalWasmJsInterop::class)

package io.quickpitch.app

import kotlin.js.Promise
import org.khronos.webgl.Uint8Array

external fun listFiles(folder: String): Promise<JsString>
external fun readText(key: String): Promise<JsString?>
external fun writeText(key: String, text: String): Promise<JsAny?>
external fun deleteFile(key: String): Promise<JsAny?>

external fun prepareMic(): Promise<JsBoolean>
external fun startMic(audioKey: String?, onLevel: (Double) -> Unit, onPartial: (String) -> Unit, onResult: (String) -> Unit): Promise<JsString>
external fun pauseMic(paused: Boolean)
external fun stopMic(): Promise<JsAny?>

external fun speak(text: String): Promise<JsBoolean>
external fun hush()

external fun loadAudio(key: String): Promise<JsBoolean>
external fun playAudio()
external fun pauseAudio()
external fun seekAudio(seconds: Double)
external fun audioPosition(): Double
external fun audioPlaying(): Boolean
external fun releaseAudio()

external fun pickFile(accept: String, onPicked: (String, Uint8Array) -> Unit, onFailed: () -> Unit)
external fun send(url: String, headers: String, body: String?): Promise<JsString>
external fun readClipboard(): Promise<JsString?>
external fun formatDate(millis: Double): String
external fun keepAwake(on: Boolean)
external fun onBrowserBack(goBack: () -> Boolean)
external fun started()
