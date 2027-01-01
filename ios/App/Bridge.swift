import AVFoundation
import EventKit
import Speech
import UIKit
import UserNotifications

/// Gerätefunktionen für die Web-App, Gegenstück zu Bridge.java. Antworten laufen über window.__pmfVoice, __pmfTts,
/// __pmfPerm, __pmfMic und __pmfHttp (siehe index.html). Alles läuft im Hauptthread.
final class Bridge: NSObject, AVSpeechSynthesizerDelegate {
    private unowned let page: WebViewController
    private let store = EKEventStore()
    private let tts = AVSpeechSynthesizer()
    private lazy var voice = VoiceInput { [weak self] in self?.page.js($0) }
    private var spoken: AVSpeechUtterance?
    private var allVoices: [AVSpeechSynthesisVoice] = []

    init(_ p: WebViewController) {
        page = p
        super.init()
        tts.delegate = self
        loadVoices()
        NotificationCenter.default.addObserver(forName: AVSpeechSynthesizer.availableVoicesDidChangeNotification, object: nil, queue: .main) { [weak self] _ in self?.loadVoices() }
    }

    /// Die Stimmenliste kann iOS minutenlang aufhalten (erster Start): im Hintergrund laden, damit die App nie hängt.
    private func loadVoices() {
        DispatchQueue.global(qos: .utility).async {
            let v = AVSpeechSynthesisVoice.speechVoices()
            DispatchQueue.main.async { [weak self] in self?.allVoices = v }
        }
    }

    static func json(_ v: Any?) -> String {
        guard let v, let d = try? JSONSerialization.data(withJSONObject: v, options: .fragmentsAllowed) else { return "null" }
        return String(decoding: d, as: UTF8.self)
    }

    // MARK: Aufrufe mit Antwort

    func call(_ name: String, _ a: [Any]) -> Any? {
        let s = a.first as? String ?? ""
        switch name {
        case "version": return Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? ""
        case "sdk": return ProcessInfo.processInfo.operatingSystemVersion.majorVersion + 1000 // Android-Nummern (<26 = altes Tablet) gelten hier nicht
        case "isPad": return UIDevice.current.userInterfaceIdiom == .pad
        case "sysBrightness": return Int(((ownBrightness ?? screen?.brightness ?? 1) * 100).rounded())
        case "dataLoad": return (try? String(contentsOf: dataFile, encoding: .utf8)) ?? ""
        case "dataSave": return save(s)
        case "micInfo": return Self.json(["app": AVAudioApplication.shared.recordPermission == .granted, "service": VoiceInput.available ? "iOS" : "", "serviceMic": SFSpeechRecognizer.authorizationStatus() == .authorized])
        case "voices": return Self.json(voices(s).map { ["name": Self.label($0), "quality": $0.quality.rawValue * 100] as [String: Any] })
        case "hasCalendar": return calendarOK
        case "calendars": return Self.json(calendars())
        case "events": return Self.json(events(a))
        case "insertEvent": return insertEvent(s)
        case "deleteEvent": return deleteEvent(s)
        default: return nil
        }
    }

    // MARK: Aufrufe ohne Antwort

    func send(_ name: String, _ a: [Any]) {
        let s = a.first as? String ?? "", on = (a.first as? NSNumber)?.boolValue ?? false
        switch name {
        case "keepScreenOn": UIApplication.shared.isIdleTimerDisabled = on
        case "immersive": page.setFullscreen(on)
        case "setOrientation": page.setOrientation(s)
        case "setBrightness": setBrightness((a.first as? NSNumber)?.intValue ?? 0)
        case "showNotification": notify(s, a.count > 1 ? a[1] as? String ?? "" : "")
        case "schedule": schedule(s)
        case "startListening": tts.stopSpeaking(at: .immediate); voice.start(s)
        case "stopListening": voice.stop()
        case "micTest": voice.measure()
        case "openSpeechSettings": if let u = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(u) }
        case "speak": speak(a)
        case "stopSpeaking": tts.stopSpeaking(at: .immediate)
        case "requestCalendar": requestCalendar()
        case "httpGet": if a.count > 1, let u = a[1] as? String { httpGet(s, u) }
        default: break
        }
    }

    // MARK: Familiendaten als Datei (wird sofort und vollständig geschrieben, gehört zur normalen Gerätesicherung)

    private lazy var dataFile: URL = {
        let dir = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir.appendingPathComponent("data.json")
    }()
    private func save(_ s: String) -> Bool { (try? Data(s.utf8).write(to: dataFile, options: .atomic)) != nil }

    // MARK: Helligkeit (iOS kennt nur die des ganzen Geräts: merken und beim Verlassen zurückstellen)

    private var screen: UIScreen? { page.view.window?.windowScene?.screen }
    private var ownBrightness: CGFloat?
    private var wanted = 0
    private func setBrightness(_ percent: Int) { wanted = percent; applyBrightness() }
    private func applyBrightness() {
        guard let screen else { return }
        if wanted == 0 {
            if let b = ownBrightness { screen.brightness = b; ownBrightness = nil }
        } else {
            if ownBrightness == nil { ownBrightness = screen.brightness }
            screen.brightness = wanted < 0 ? 0 : CGFloat(min(wanted, 100)) / 100
        }
    }
    func active(_ on: Bool) {
        if on { applyBrightness() } else {
            if let b = ownBrightness { screen?.brightness = b; ownBrightness = nil }
            voice.stop()
        }
    }

    // MARK: Meldungen

    private func notify(_ title: String, _ text: String) {
        let c = UNMutableNotificationContent()
        c.title = title; c.body = text; c.sound = .default
        UNUserNotificationCenter.current().add(UNNotificationRequest(identifier: UUID().uuidString, content: c, trigger: nil))
    }
    /// Ersetzt alle vorgeplanten Meldungen. json: [{at: Millisekunden, title, sub, alarm}]. Die Erlaubnis wird erst gefragt, wenn es etwas zu melden gibt.
    private func schedule(_ json: String) {
        guard let list = (try? JSONSerialization.jsonObject(with: Data(json.utf8))) as? [[String: Any]] else { return }
        let center = UNUserNotificationCenter.current()
        let apply = {
            center.removeAllPendingNotificationRequests()
            for (i, x) in list.enumerated() {
                let wait = ((x["at"] as? NSNumber)?.doubleValue ?? 0) / 1000 - Date().timeIntervalSince1970
                guard wait > 0.5 else { continue }
                let c = UNMutableNotificationContent()
                c.title = x["title"] as? String ?? ""
                c.body = x["sub"] as? String ?? ""
                c.sound = x["alarm"] as? Bool == true ? UNNotificationSound(named: UNNotificationSoundName("wecker.wav")) : .default
                center.add(UNNotificationRequest(identifier: "pmf\(i)", content: c, trigger: UNTimeIntervalNotificationTrigger(timeInterval: wait, repeats: false)))
            }
        }
        if list.isEmpty { return center.removeAllPendingNotificationRequests() }
        center.getNotificationSettings { s in
            if s.authorizationStatus == .notDetermined {
                center.requestAuthorization(options: [.alert, .sound]) { ok, _ in if ok { apply() } }
            } else { apply() }
        }
    }

    // MARK: Sprachausgabe

    private func voices(_ lang: String) -> [AVSpeechSynthesisVoice] {
        let l = String((lang.isEmpty ? "de" : lang).prefix(2))
        return allVoices.filter { $0.language.hasPrefix(l) && !$0.voiceTraits.contains(.isNoveltyVoice) }.sorted { $0.quality.rawValue > $1.quality.rawValue }
    }
    private static func label(_ v: AVSpeechSynthesisVoice) -> String {
        v.quality == .premium ? v.name + " · Premium" : v.quality == .enhanced ? v.name + " · Enhanced" : v.name
    }
    private func speak(_ a: [Any]) {
        let text = a.first as? String ?? "", lang = a.count > 1 ? a[1] as? String ?? "de-DE" : "de-DE"
        let rate = a.count > 2 ? (a[2] as? NSNumber)?.floatValue ?? 1 : 1, want = a.count > 3 ? a[3] as? String ?? "" : ""
        let u = AVSpeechUtterance(string: text), list = voices(lang)
        u.voice = list.first { Self.label($0) == want } ?? list.first { $0.quality != .default } ?? AVSpeechSynthesisVoice(language: lang)
        u.rate = min(AVSpeechUtteranceMaximumSpeechRate, AVSpeechUtteranceDefaultSpeechRate * (rate > 0 ? rate : 1))
        spoken = u
        tts.stopSpeaking(at: .immediate)
        try? AVAudioSession.sharedInstance().setCategory(.playback, options: .duckOthers)
        tts.speak(u)
    }
    private func spokenDone(_ u: AVSpeechUtterance) {
        DispatchQueue.main.async {
            guard self.spoken === u else { return } // Meldung einer abgebrochenen Ansage nicht der nächsten zurechnen
            self.spoken = nil
            self.page.js("window.__pmfTts&&window.__pmfTts('done')")
        }
    }
    func speechSynthesizer(_ s: AVSpeechSynthesizer, didFinish u: AVSpeechUtterance) { spokenDone(u) }
    func speechSynthesizer(_ s: AVSpeechSynthesizer, didCancel u: AVSpeechUtterance) { spokenDone(u) }

    // MARK: Kalender des Geräts

    private var calendarOK: Bool { EKEventStore.authorizationStatus(for: .event) == .fullAccess }
    private func requestCalendar() {
        store.requestFullAccessToEvents { ok, _ in
            DispatchQueue.main.async {
                if ok { self.store.reset() }
                self.page.js("window.__pmfPerm&&window.__pmfPerm('calendar',\(ok))")
            }
        }
    }
    private func calendars() -> [[String: Any]] {
        guard calendarOK else { return [] }
        let main = store.defaultCalendarForNewEvents?.calendarIdentifier
        return store.calendars(for: .event).map { c in
            var r: CGFloat = 0, g: CGFloat = 0, b: CGFloat = 0
            UIColor(cgColor: c.cgColor).getRed(&r, green: &g, blue: &b, alpha: nil)
            let hex = [r, g, b].map { String(format: "%02X", Int((min(max($0, 0), 1) * 255).rounded())) }.joined()
            return ["id": c.calendarIdentifier, "summary": c.title, "account": c.source?.title ?? "", "backgroundColor": "#" + hex,
                    "accessRole": c.allowsContentModifications ? "owner" : "reader", "primary": c.calendarIdentifier == main]
        }
    }
    /// Ganztägige Termine liefert index.html wie Android erwartet: Beginn und Ende (ausschließlich) um Mitternacht UTC.
    private static func utcDay(_ d: Date, plus days: Int = 0) -> Double {
        var utc = Calendar(identifier: .gregorian)
        utc.timeZone = TimeZone(identifier: "UTC")!
        let day = utc.date(from: Calendar.current.dateComponents([.year, .month, .day], from: d)) ?? d
        return (utc.date(byAdding: .day, value: days, to: day) ?? day).timeIntervalSince1970 * 1000
    }
    private func events(_ a: [Any]) -> [[String: Any]] {
        guard calendarOK, a.count > 2, let from = a[0] as? NSNumber, let to = a[1] as? NSNumber, let ids = a[2] as? String else { return [] }
        let cals = ids.split(separator: ",").compactMap { store.calendar(withIdentifier: String($0)) }
        if cals.isEmpty { return [] }
        let p = store.predicateForEvents(withStart: Date(timeIntervalSince1970: from.doubleValue / 1000), end: Date(timeIntervalSince1970: to.doubleValue / 1000), calendars: cals)
        return store.events(matching: p).compactMap { e in
            guard let id = e.eventIdentifier, let start = e.startDate, let end = e.endDate else { return nil }
            return ["id": id, "title": e.title ?? "", "allDay": e.isAllDay, "cal": e.calendar.calendarIdentifier, "loc": e.location ?? "", "desc": e.notes ?? "",
                    "begin": e.isAllDay ? Self.utcDay(start) : start.timeIntervalSince1970 * 1000, "end": e.isAllDay ? Self.utcDay(end, plus: 1) : end.timeIntervalSince1970 * 1000]
        }
    }
    /// json: {cal,title,desc,date:"YYYY-MM-DD",start:"HH:MM"|"",end:"HH:MM"|"",rrule:"FREQ=WEEKLY"|""}. Antwort: ID oder "error:…".
    private func insertEvent(_ json: String) -> String {
        guard calendarOK else { return "error:Kalender-Zugriff fehlt" }
        guard let j = (try? JSONSerialization.jsonObject(with: Data(json.utf8))) as? [String: Any],
              let cal = (j["cal"] as? String).flatMap({ store.calendar(withIdentifier: $0) }) else { return "error:Kalender nicht gefunden" }
        let day = (j["date"] as? String ?? "").split(separator: "-").compactMap { Int($0) }
        guard day.count == 3 else { return "error:Datum fehlt" }
        let time = { (k: String) -> Date? in
            let t = (j[k] as? String ?? "").split(separator: ":").compactMap { Int($0) }
            guard t.count >= 2 else { return nil }
            return Calendar.current.date(from: DateComponents(year: day[0], month: day[1], day: day[2], hour: t[0], minute: t[1]))
        }
        let e = EKEvent(eventStore: store)
        e.calendar = cal
        e.title = j["title"] as? String ?? "Termin"
        e.notes = (j["desc"] as? String).flatMap { $0.isEmpty ? nil : $0 }
        if let s = time("start") {
            e.startDate = s
            e.endDate = time("end").flatMap { $0 > s ? $0 : nil } ?? s.addingTimeInterval(3600)
        } else {
            guard let d = Calendar.current.date(from: DateComponents(year: day[0], month: day[1], day: day[2])) else { return "error:Datum ungültig" }
            e.isAllDay = true
            e.startDate = d
            e.endDate = d
        }
        let freq: [String: EKRecurrenceFrequency] = ["FREQ=WEEKLY": .weekly, "FREQ=MONTHLY": .monthly, "FREQ=YEARLY": .yearly]
        if let f = freq[j["rrule"] as? String ?? ""] { e.addRecurrenceRule(EKRecurrenceRule(recurrenceWith: f, interval: 1, end: nil)) }
        do { try store.save(e, span: .futureEvents); return e.eventIdentifier ?? "ok" } catch { return "error:" + error.localizedDescription }
    }
    private func deleteEvent(_ id: String) -> Bool {
        guard calendarOK, let e = store.event(withIdentifier: id) else { return false }
        return (try? store.remove(e, span: .futureEvents)) != nil
    }

    // MARK: Abruf ohne Browser-Sperre, nur für Wetter und Moschee-Zeiten

    private static func allowed(_ u: URL) -> Bool {
        guard u.scheme == "https", let h = u.host else { return false }
        return ["mawaqit.net", "open-meteo.com"].contains { h == $0 || h.hasSuffix("." + $0) }
    }
    private func httpGet(_ id: String, _ address: String) {
        let done = { (code: Int, body: String) in self.page.js("window.__pmfHttp&&window.__pmfHttp(\(Self.json(id)),\(code),\(Self.json(body)))") }
        guard let u = URL(string: address), Self.allowed(u) else { return done(0, "nicht erlaubt") }
        var r = URLRequest(url: u, timeoutInterval: 15)
        r.setValue("PlanMyFamily (iOS)", forHTTPHeaderField: "User-Agent")
        r.setValue("application/json,text/html", forHTTPHeaderField: "Accept")
        URLSession.shared.dataTask(with: r) { d, res, err in
            if let h = res as? HTTPURLResponse { done(h.statusCode, String(decoding: (d ?? Data()).prefix(3_000_000), as: UTF8.self)) }
            else { done(0, err?.localizedDescription ?? "Fehler") }
        }.resume()
    }
}
