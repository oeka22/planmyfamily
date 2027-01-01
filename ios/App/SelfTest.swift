#if DEBUG
import Foundation
import WebKit

/// Nur in Testversionen (nie im App Store): startet die App mit vorbereiteten Daten für den automatischen Test und die
/// Bilder für den App Store. PMF_SEED = JSON {"fh.data": …, "fh.dev": …}, PMF_JS = Skript, Antwort landet in Documents/selftest.json.
enum SelfTest {
    static func start(_ page: WebViewController) {
        let env = ProcessInfo.processInfo.environment
        guard let code = env["PMF_JS"] else { return }
        let seed = env["PMF_SEED"] ?? "{}"
        DispatchQueue.main.asyncAfter(deadline: .now() + 2) {
            page.web.callAsyncJavaScript("for(const[k,v]of Object.entries(JSON.parse(seed)))localStorage.setItem(k,JSON.stringify(v));if(JSON.parse(seed)['fh.data'])AndroidPMF.dataSave(JSON.stringify(JSON.parse(seed)['fh.data']));location.reload()", arguments: ["seed": seed], in: nil, in: .page) { _ in }
            DispatchQueue.main.asyncAfter(deadline: .now() + 5) {
                page.web.callAsyncJavaScript(code, arguments: [:], in: nil, in: .page) { r in
                    var out: String
                    switch r { case .success(let v): out = Bridge.json(v); case .failure(let e): out = Bridge.json(["error": String(describing: e)]) }
                    if out.isEmpty { out = "null" }
                    let f = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0].appendingPathComponent("selftest.json")
                    try? out.write(to: f, atomically: true, encoding: .utf8)
                }
            }
        }
    }
}
#endif
