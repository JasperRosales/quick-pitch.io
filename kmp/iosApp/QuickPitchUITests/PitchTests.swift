import XCTest

/// Runs the real app on a simulator, speech engine included. A recorded clip stands in for the microphone.
/// QUICK_PITCH_CLIP is the clip and QUICK_PITCH_SHOTS is where to save pictures, both on the Mac.
final class PitchTests: XCTestCase {
    private let app = XCUIApplication()
    private let springboard = XCUIApplication(bundleIdentifier: "com.apple.springboard")
    private let settings = ProcessInfo.processInfo.environment

    override func setUp() {
        continueAfterFailure = false
        XCUIDevice.shared.orientation = .portrait
    }

    func testPitchFromTopicToSavedFeedback() throws {
        app.launchEnvironment["QUICK_PITCH_CLIP"] = try XCTUnwrap(settings["QUICK_PITCH_CLIP"])
        app.launch()
        shoot("00-launch")
        find("Quick pitch")
        shoot("01-home")
        tap("Quick pitch")
        find("to think")
        shoot("02-topic")
        tap("Start")
        find("Pause", within: 30)
        sleep(16)
        shoot("03-live")
        tap("Pause")
        find("Resume")
        shoot("04-paused")
        tap("Resume")
        sleep(3)
        tap("Finish")
        find("Fix this next", within: 30)
        shoot("05-feedback")

        find("What was heard")
        find("imagine you lose your phone")
        find("two hundred students")
        reach("Play recording")
        shoot("06-heard")
        tap("Play recording")
        find("Pause recording")

        // The swipe from the left edge goes back.
        app.coordinate(withNormalizedOffset: CGVector(dx: 0, dy: 0.5)).press(forDuration: 0.05, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: 0.8, dy: 0.5)))
        find("Quick pitch")
        XCUIDevice.shared.orientation = .landscapeLeft
        sleep(2)
        shoot("07-landscape")
        XCUIDevice.shared.orientation = .portrait

        app.terminate()
        app.launch()
        tap("History")
        find("Business")
        sleep(1)
        shoot("08-history-after-restart")
    }

    /// The simulator may have no microphone, but asking for it and opening it must never crash.
    func testRealMicrophoneIsAskedForAndOpened() {
        app.resetAuthorizationStatus(for: .microphone)
        app.launch()
        tap("Quick pitch")
        find("to think")
        tap("Start")
        let allow = springboard.buttons["Allow"]
        XCTAssert(allow.waitForExistence(timeout: 15), "No microphone question")
        shoot("10-microphone")
        allow.tap()
        find("Pause", within: 30)
        sleep(4)
        shoot("11-real-microphone")
        XCTAssertEqual(app.state, .runningForeground)
    }

    /// The key is made up, so Google must turn it down. What matters is that it is found without another tap.
    func testGeminiKeyIsPickedUpOnReturn() {
        app.launch()
        tap("Settings")
        reach("Get my free key")
        shoot("20-settings")
        tap("Get my free key")
        let safari = XCUIApplication(bundleIdentifier: "com.apple.mobilesafari")
        XCTAssert(safari.wait(for: .runningForeground, timeout: 30), "Google's page didn't open")
        UIPasteboard.general.string = "AIza" + String(repeating: "x", count: 35)
        app.activate()
        let paste = springboard.buttons["Allow Paste"]
        if paste.waitForExistence(timeout: 15) {
            shoot("21-paste-question")
            paste.tap()
        }
        find("Google didn't accept that key", within: 60)
        shoot("22-key-refused")
    }

    func testSlidesAreImportedFromFiles() throws {
        app.launch()
        tap("Materials")
        find("Nothing here yet")
        tap("Add a file")
        sleep(4)
        shoot("30-files")
        let deck = app.cells.containing(NSPredicate(format: "label CONTAINS 'Lost and Found'")).firstMatch
        if !deck.waitForExistence(timeout: 10), app.buttons["Browse"].firstMatch.exists { app.buttons["Browse"].firstMatch.tap() }
        XCTAssert(deck.waitForExistence(timeout: 20), app.debugDescription)
        deck.tap()
        find("Pitch this", within: 20)
        sleep(2)
        shoot("31-slides")
    }

    // MARK: Helpers

    @discardableResult
    private func find(_ text: String, within seconds: TimeInterval = 15) -> XCUIElement {
        let found = app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS %@", text)).firstMatch
        if !found.waitForExistence(timeout: seconds) {
            shoot("failed-" + text.replacingOccurrences(of: " ", with: "-"))
            XCTFail("\"\(text)\" never appeared.\n\(app.debugDescription)")
        }
        return found
    }

    private func tap(_ label: String) {
        find(label)
        let exact = app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", label)).firstMatch
        (exact.exists ? exact : find(label)).coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
    }

    /// Scrolls down until it can be tapped.
    private func reach(_ label: String) {
        let target = app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", label)).firstMatch
        for _ in 0..<8 where !(target.exists && target.frame.midY < app.frame.height * 0.8 && target.frame.midY > app.frame.height * 0.1) {
            app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.7)).press(forDuration: 0.05, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.35)))
        }
        XCTAssert(target.exists, "\"\(label)\" couldn't be scrolled to.\n\(app.debugDescription)")
    }

    private func shoot(_ name: String) {
        guard let folder = settings["QUICK_PITCH_SHOTS"] else { return }
        try? XCUIScreen.main.screenshot().pngRepresentation.write(to: URL(fileURLWithPath: folder).appendingPathComponent(name + ".png"))
    }
}
