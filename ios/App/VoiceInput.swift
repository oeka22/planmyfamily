import AVFoundation
import Speech

/// Spracheingabe. Meldet an die Web-App: listening(), partial(Text bisher), final(fertiger Text), end(Grund).
/// Wenn das Gerät es kann, bleibt die Erkennung ganz auf dem Gerät; sonst hilft Apples Server.
final class VoiceInput {
    private let js: (String) -> Void
    private let engine = AVAudioEngine()
    private var request: SFSpeechAudioBufferRecognitionRequest?
    private var task: SFSpeechRecognitionTask?
    private var partial = "", sent = ""
    private var run = 0          // jede Aufnahme bekommt eine Nummer: späte Meldungen einer alten Aufnahme zählen nicht
    private var tapped = false

    init(js: @escaping (String) -> Void) { self.js = js }

    static var available: Bool { SFSpeechRecognizer(locale: Locale(identifier: "de-DE"))?.isAvailable ?? false }

    private func end(_ reason: String) {
        run += 1
        stopAudio()
        task?.cancel(); task = nil
        js("window.__pmfVoice&&__pmfVoice.end(\(Bridge.json(reason)))")
    }
    private func stopAudio() {
        if engine.isRunning { engine.stop() }
        if tapped { engine.inputNode.removeTap(onBus: 0); tapped = false }
        request?.endAudio(); request = nil
        // Wieder laut und über den Lautsprecher, sonst klingen Wecker und Ansagen danach leise
        try? AVAudioSession.sharedInstance().setCategory(.playback)
    }
    private func final(_ t: String) { if !t.isEmpty { js("window.__pmfVoice&&__pmfVoice.final(\(Bridge.json(t)))") } }

    func start(_ lang: String) {
        run += 1
        let me = run
        stopAudio(); task?.cancel(); task = nil
        partial = ""; sent = ""
        SFSpeechRecognizer.requestAuthorization { st in
            AVAudioApplication.requestRecordPermission { mic in
                DispatchQueue.main.async {
                    guard me == self.run else { return }
                    guard st == .authorized, mic else { return self.end("no_permission") }
                    self.listen(lang.isEmpty ? "de-DE" : lang, me)
                }
            }
        }
    }

    private func openMic(_ tap: @escaping AVAudioNodeTapBlock) -> Bool {
        do {
            let s = AVAudioSession.sharedInstance()
            try s.setCategory(.playAndRecord, mode: .measurement, options: [.duckOthers, .defaultToSpeaker, .allowBluetoothHFP])
            try s.setActive(true, options: .notifyOthersOnDeactivation)
            let f = engine.inputNode.outputFormat(forBus: 0)
            guard f.sampleRate > 0, f.channelCount > 0 else { return false }
            engine.inputNode.installTap(onBus: 0, bufferSize: 1024, format: f, block: tap)
            tapped = true
            engine.prepare()
            try engine.start()
            return true
        } catch { return false }
    }

    private func listen(_ lang: String, _ me: Int) {
        guard let rec = SFSpeechRecognizer(locale: Locale(identifier: lang)) else { return end("error_12") }
        guard rec.isAvailable else { return end("error_no_service") }
        let r = SFSpeechAudioBufferRecognitionRequest()
        r.shouldReportPartialResults = true
        r.requiresOnDeviceRecognition = rec.supportsOnDeviceRecognition
        r.addsPunctuation = false
        request = r
        guard openMic({ b, _ in r.append(b) }) else { return end("error_3") }
        task = rec.recognitionTask(with: r) { res, err in
            DispatchQueue.main.async {
                guard me == self.run else { return }
                if let res { self.result(res) }
                if err != nil || res?.isFinal == true {
                    self.final(self.partial); self.partial = ""
                    // 1110 = nichts gesprochen, 203 = nichts verstanden: kein Fehler, nur Stille
                    let code = (err as NSError?)?.code ?? 0
                    self.end(err == nil || !self.sent.isEmpty || [203, 209, 216, 301, 1110].contains(code) ? "stopped" : "error_\(code)")
                }
            }
        }
        js("window.__pmfVoice&&__pmfVoice.listening()")
    }

    /// Auf dem Gerät beginnt iOS nach einer Sprechpause mit leerem Text neu; speechRecognitionMetadata zeigt das Ende eines
    /// solchen Abschnitts. Er wird dann sofort übergeben, sonst ginge er verloren.
    private func result(_ res: SFSpeechRecognitionResult) {
        var t = res.bestTranscription.formattedString
        if !sent.isEmpty, t.hasPrefix(sent) { t = String(t.dropFirst(sent.count)).trimmingCharacters(in: .whitespaces) }
        if t.isEmpty { return }
        if res.speechRecognitionMetadata != nil || res.isFinal {
            final(t); sent = res.bestTranscription.formattedString; partial = ""
        } else {
            partial = t
            js("window.__pmfVoice&&__pmfVoice.partial(\(Bridge.json(t)))")
        }
    }

    func stop() {
        guard request != nil else { return }
        let me = run
        stopAudio()
        task?.finish()
        DispatchQueue.main.asyncAfter(deadline: .now() + 3) {
            guard me == self.run else { return }
            self.final(self.partial); self.partial = ""
            self.end("stopped")
        }
    }

    /// „Mikrofon prüfen“: drei Sekunden nur die Lautstärke messen, nichts wird gespeichert. 0–32767, -1 = Mikrofon lässt sich nicht öffnen.
    func measure() {
        run += 1
        let me = run
        stopAudio(); task?.cancel(); task = nil
        AVAudioApplication.requestRecordPermission { ok in
            DispatchQueue.main.async {
                guard me == self.run else { return }
                let peak = Peak()
                let open = ok && self.openMic { b, _ in
                    guard let p = b.floatChannelData?[0] else { return }
                    var m: Float = 0
                    for i in 0..<Int(b.frameLength) { m = max(m, abs(p[i])) }
                    DispatchQueue.main.async { peak.value = max(peak.value, m) }
                }
                DispatchQueue.main.asyncAfter(deadline: .now() + (open ? 3 : 0)) {
                    guard me == self.run else { return }
                    self.stopAudio()
                    self.js("window.__pmfMic&&window.__pmfMic(\(open ? Int(min(1, peak.value) * 32767) : -1))")
                }
            }
        }
    }
    private final class Peak { var value: Float = 0 }
}
