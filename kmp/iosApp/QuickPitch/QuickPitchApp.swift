import QuickPitchKit
import UIKit

@main
final class AppDelegate: UIResponder, UIApplicationDelegate {}

final class SceneDelegate: UIResponder, UIWindowSceneDelegate {
    var window: UIWindow?

    func scene(_ scene: UIScene, willConnectTo session: UISceneSession, options: UIScene.ConnectionOptions) {
        guard let scene = scene as? UIWindowScene else { return }
        window = UIWindow(windowScene: scene)
        window?.rootViewController = PitchController()
        window?.makeKeyAndVisible()
    }
}

/// Holds the shared app, and gives the status bar text that can be read on whatever screen is showing.
final class PitchController: UIViewController {
    private var dark = false {
        didSet { setNeedsStatusBarAppearanceUpdate() }
    }

    override var preferredStatusBarStyle: UIStatusBarStyle { dark ? .lightContent : .darkContent }

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = UIColor(named: "LaunchGround")
        let version = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String
        let app = IosPlatformKt.quickPitch(speech: Vosk(), clip: Self.clip, version: version) { [weak self] dark in self?.dark = dark.boolValue }
        addChild(app)
        app.view.frame = view.bounds
        app.view.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        view.addSubview(app.view)
        app.didMove(toParent: self)
    }

    /// A recording to listen to instead of the microphone. Only the simulator accepts one, for the tests.
    private static var clip: String? {
        #if targetEnvironment(simulator)
        return ProcessInfo.processInfo.environment["QUICK_PITCH_CLIP"]
        #else
        return nil
        #endif
    }
}
