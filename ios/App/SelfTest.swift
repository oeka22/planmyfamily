#if DEBUG
import Foundation
import WebKit

/// Nur in Testversionen (nie im App Store): startet die App mit vorbereiteten Daten für den automatischen Test und die
/// Bilder für den App Store. PMF_SEED = JSON {"fh.data": …, "fh.dev": …}, PMF_JS = Skript, Antwort landet in Documents/selftest.json.
enum SelfTest {
    private static let env = ProcessInfo.processInfo.environment

    /// Daten einspielen, bevor die Web-App startet. Nach bridge.js anmelden.
    static func prepare(_ c: WKUserContentController) {
        guard env["PMF_JS"] != nil, let seed = env["PMF_SEED"] else { return }
        let js = "{const s=\(seed);for(const k in s)localStorage.setItem(k,JSON.stringify(s[k]));AndroidPMF.dataSave(JSON.stringify(s['fh.data']))}"
        c.addUserScript(WKUserScript(source: js, injectionTime: .atDocumentStart, forMainFrameOnly: true))
    }

    static func start(_ page: WebViewController, _ tries: Int = 0) {
        guard let code = env["PMF_JS"] else { return }
        DispatchQueue.main.asyncAfter(deadline: .now() + 1) {
            // Auf einem langsamen Simulator dauert der Start. Vorher liefe das Skript auf einer leeren Seite ohne localStorage.
            if page.web.isLoading || page.web.url?.scheme != "pmf", tries < 150 { return start(page, tries + 1) }
            DispatchQueue.main.asyncAfter(deadline: .now() + 3) { run(code, page) }
        }
    }

    private static func run(_ code: String, _ page: WebViewController) {
        page.web.callAsyncJavaScript(code, arguments: [:], in: nil, in: .page) { r in
            let out: String
            switch r {
            case .success(let v): out = Bridge.json(v)
            case .failure(let e): out = Bridge.json(["error": String(describing: e)])
            }
            let f = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0].appendingPathComponent("selftest.json")
            try? out.write(to: f, atomically: true, encoding: .utf8)
        }
    }
}
#endif
