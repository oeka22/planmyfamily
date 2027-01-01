import UIKit
import WebKit

/// Zeigt die Web-App aus dem Ordner www unter der eigenen Adresse pmf://app/ (eigener Speicher, kein Internet nötig).
final class WebViewController: UIViewController, WKNavigationDelegate, WKUIDelegate, WKURLSchemeHandler {
    static let scheme = "pmf"
    private(set) var web: WKWebView!
    private var bridge: Bridge!
    private let plum = UIColor(named: "Plum") ?? .black
    private var fullscreen = true
    private var shown = false, loads = 0
    private var mask: UIInterfaceOrientationMask = UIDevice.current.userInterfaceIdiom == .pad ? .all : .allButUpsideDown

    override var prefersStatusBarHidden: Bool { fullscreen && UIDevice.current.userInterfaceIdiom == .pad }
    override var preferredStatusBarStyle: UIStatusBarStyle { .lightContent }
    override var prefersHomeIndicatorAutoHidden: Bool { fullscreen }
    override var supportedInterfaceOrientations: UIInterfaceOrientationMask { mask }

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = plum
        bridge = Bridge(self)

        let c = WKWebViewConfiguration()
        c.setURLSchemeHandler(self, forURLScheme: Self.scheme)
        c.allowsInlineMediaPlayback = true
        c.mediaTypesRequiringUserActionForPlayback = [] // Wecker und Timer dürfen ohne Antippen klingeln
        c.userContentController.add(WeakHandler(bridge), name: "pmf")
        if let url = Self.www.map({ $0.appendingPathComponent("bridge.js") }), let js = try? String(contentsOf: url, encoding: .utf8) {
            c.userContentController.addUserScript(WKUserScript(source: js, injectionTime: .atDocumentStart, forMainFrameOnly: true))
        }

        #if DEBUG
        SelfTest.prepare(c.userContentController)
        #endif

        web = WKWebView(frame: .zero, configuration: c)
        web.navigationDelegate = self
        web.uiDelegate = self
        web.isOpaque = false
        web.backgroundColor = plum
        web.scrollView.backgroundColor = plum
        web.scrollView.contentInsetAdjustmentBehavior = .never
        web.scrollView.bounces = false
        #if DEBUG
        web.isInspectable = true
        #endif
        web.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(web)
        // iPhone: Platz lassen für Kamera-Insel und Home-Balken. iPad: bis an den Rand, wie ein Bild an der Wand.
        let safe = view.safeAreaLayoutGuide, pad = UIDevice.current.userInterfaceIdiom == .pad
        NSLayoutConstraint.activate([
            web.topAnchor.constraint(equalTo: safe.topAnchor),
            web.leadingAnchor.constraint(equalTo: pad ? view.leadingAnchor : safe.leadingAnchor),
            web.trailingAnchor.constraint(equalTo: pad ? view.trailingAnchor : safe.trailingAnchor),
            web.bottomAnchor.constraint(equalTo: pad ? view.bottomAnchor : safe.bottomAnchor)
        ])
        load()
        #if DEBUG
        SelfTest.start(self)
        #endif
    }

    /// Kommt die Seite nicht (die Anzeige von iOS startet selten nicht richtig), neu laden statt leer zu bleiben.
    private func load(_ patience: Double = 15) {
        shown = false
        web.load(URLRequest(url: URL(string: "\(Self.scheme)://app/index.html")!))
        loads += 1
        let n = loads
        DispatchQueue.main.asyncAfter(deadline: .now() + patience) { [weak self] in
            guard let self, !self.shown, n == self.loads else { return }
            self.web.stopLoading()
            self.load(min(patience * 2, 120))
        }
    }
    func webView(_ webView: WKWebView, didCommit navigation: WKNavigation!) { shown = true }

    /// JavaScript in der Web-App ausführen.
    func js(_ code: String) {
        DispatchQueue.main.async { self.web.evaluateJavaScript(code, completionHandler: nil) }
    }

    // MARK: Von der App gesteuert

    func resume() {
        bridge?.active(true)
        js("window.__pmfResume&&window.__pmfResume()")
    }
    func pause() { bridge?.active(false) }
    func stop() {
        // Etwas Zeit erbitten, damit die Web-App die nächsten Meldungen noch übergeben kann
        var id = UIBackgroundTaskIdentifier.invalid
        let end = { if id != .invalid { UIApplication.shared.endBackgroundTask(id); id = .invalid } }
        id = UIApplication.shared.beginBackgroundTask(expirationHandler: end)
        web.evaluateJavaScript("window.__pmfStop&&window.__pmfStop();0") { _, _ in DispatchQueue.main.asyncAfter(deadline: .now() + 1, execute: end) }
    }
    func setFullscreen(_ on: Bool) {
        fullscreen = on
        setNeedsStatusBarAppearanceUpdate()
        setNeedsUpdateOfHomeIndicatorAutoHidden()
    }
    func setOrientation(_ o: String) {
        mask = o == "landscape" ? .landscape : o == "portrait" ? .portrait : UIDevice.current.userInterfaceIdiom == .pad ? .all : .allButUpsideDown
        setNeedsUpdateOfSupportedInterfaceOrientations()
        view.window?.windowScene?.requestGeometryUpdate(.iOS(interfaceOrientations: mask)) { _ in }
    }

    // MARK: Dateien der Web-App

    static let www = Bundle.main.resourceURL?.appendingPathComponent("www", isDirectory: true).standardizedFileURL

    func webView(_ webView: WKWebView, start task: WKURLSchemeTask) {
        guard let url = task.request.url, let root = Self.www else { return task.didFailWithError(URLError(.badURL)) }
        let path = url.path.isEmpty || url.path == "/" ? "/index.html" : url.path
        let file = root.appendingPathComponent(path).standardizedFileURL
        guard file.path.hasPrefix(root.path + "/"), let data = try? Data(contentsOf: file) else {
            task.didReceive(HTTPURLResponse(url: url, statusCode: 404, httpVersion: nil, headerFields: nil)!)
            task.didFinish()
            return
        }
        let types = ["html": "text/html; charset=utf-8", "js": "text/javascript; charset=utf-8", "css": "text/css; charset=utf-8", "woff2": "font/woff2", "png": "image/png"]
        let head = ["Content-Type": types[file.pathExtension] ?? "application/octet-stream", "Content-Length": String(data.count), "Cache-Control": "no-store"]
        task.didReceive(HTTPURLResponse(url: url, statusCode: 200, httpVersion: "HTTP/1.1", headerFields: head)!)
        task.didReceive(data)
        task.didFinish()
    }
    func webView(_ webView: WKWebView, stop task: WKURLSchemeTask) { }

    // MARK: Links und Fenster

    private func openOutside(_ url: URL?) {
        guard let url, ["https", "http", "tel", "mailto"].contains(url.scheme ?? "") else { return }
        UIApplication.shared.open(url)
    }
    /// Nur die eigene Seite läuft in der App. Alles andere öffnet Safari, das Telefon oder Mail.
    func webView(_ webView: WKWebView, decidePolicyFor action: WKNavigationAction, decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
        let url = action.request.url
        if url?.scheme == Self.scheme || url?.absoluteString == "about:blank" { return decisionHandler(.allow) }
        decisionHandler(.cancel)
        if action.navigationType == .linkActivated { openOutside(url) }
    }
    func webView(_ webView: WKWebView, createWebViewWith configuration: WKWebViewConfiguration, for action: WKNavigationAction, windowFeatures: WKWindowFeatures) -> WKWebView? {
        openOutside(action.request.url)
        return nil
    }
    /// iOS hat die Web-Ansicht wegen Speichermangels beendet: neu laden. Die Daten liegen sicher in der Datei.
    func webViewWebContentProcessDidTerminate(_ webView: WKWebView) { load() }

    /// Aufrufe der Brücke mit Antwort (siehe web/bridge.js). Ein echtes Eingabefenster gibt es nicht.
    func webView(_ webView: WKWebView, runJavaScriptTextInputPanelWithPrompt prompt: String, defaultText: String?, initiatedByFrame frame: WKFrameInfo, completionHandler: @escaping (String?) -> Void) {
        guard prompt == "pmf", frame.isMainFrame, frame.securityOrigin.protocol == Self.scheme,
              let call = defaultText.flatMap({ try? JSONSerialization.jsonObject(with: Data($0.utf8)) }) as? [Any], let name = call.first as? String
        else { return completionHandler(nil) }
        completionHandler(Bridge.json(bridge.call(name, Array(call.dropFirst()))))
    }
}

/// Die Web-Ansicht hält ihren Empfänger fest; ohne diese Zwischenstation gäbe es einen Kreis.
private final class WeakHandler: NSObject, WKScriptMessageHandler {
    weak var target: Bridge?
    init(_ t: Bridge) { target = t }
    func userContentController(_ c: WKUserContentController, didReceive m: WKScriptMessage) {
        guard m.frameInfo.isMainFrame, m.frameInfo.securityOrigin.protocol == WebViewController.scheme,
              let a = m.body as? [Any], let name = a.first as? String else { return }
        target?.send(name, Array(a.dropFirst()))
    }
}
