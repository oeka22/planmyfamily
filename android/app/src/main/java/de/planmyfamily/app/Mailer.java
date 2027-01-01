package de.planmyfamily.app;

import android.util.Base64;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * Verschickt eine einfache Text-Mail über das eigene Postfach (SMTP, von Anfang an verschlüsselt, üblicherweise Port 465).
 * Ergebnis: "ok", "auth" (Anmeldung abgelehnt), "bad" (Server lehnt Empfänger oder Mail ab), "net" (keine Verbindung, später nochmal),
 * "unsure" (Mail übergeben, Bestätigung fehlt; nicht nochmal schicken, sonst kommt sie doppelt).
 */
final class Mailer {
    static final Pattern ADDRESS = Pattern.compile("[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+");

    static final class Result {
        final String state, detail;
        Result(String s, String d) { state = s; detail = d == null ? "" : d; }
    }

    private static final class Refused extends IOException {
        final int code;
        Refused(int c, String m) { super(m); code = c; }
    }

    private BufferedReader in;
    private OutputStream out;

    private Mailer() { }

    static Result send(SSLSocketFactory tls, String host, int port, String user, String pass, String to, String subject, String text) {
        if (!ADDRESS.matcher(user).matches() || !ADDRESS.matcher(to).matches()) return new Result("bad", "Adresse ungültig");
        return new Mailer().run(tls, host, port, user, pass, to, subject, text);
    }

    private Result run(SSLSocketFactory tls, String host, int port, String user, String pass, String to, String subject, String text) {
        String step = "net";
        try (Socket raw = new Socket()) {
            raw.connect(new InetSocketAddress(host, port), 15000);
            raw.setSoTimeout(20000);
            try (SSLSocket s = (SSLSocket) tls.createSocket(raw, host, port, true)) {
                // Ohne diese Zeile prüft Android nicht, ob das Zertifikat wirklich zu diesem Server gehört
                SSLParameters p = s.getSSLParameters();
                p.setEndpointIdentificationAlgorithm("HTTPS");
                s.setSSLParameters(p);
                s.startHandshake();
                in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                out = s.getOutputStream();
                reply(2);
                say("EHLO planmyfamily.local", 2);
                step = "auth";
                say("AUTH LOGIN", 3);
                say(b64(user), 3);
                say(b64(pass), 2);
                step = "bad";
                say("MAIL FROM:<" + user + ">", 2);
                say("RCPT TO:<" + to + ">", 2);
                say("DATA", 3);
                write(message(user, to, subject, text) + "\r\n.\r\n");
                step = "unsure";
                reply(2);
                step = "ok";
                say("QUIT", 2);
                return new Result("ok", "");
            }
        } catch (Refused e) {
            if (step.equals("ok")) return new Result("ok", "");
            // 4xx = vorübergehend (z. B. Server überlastet): später nochmal
            if (e.code < 500) return new Result("net", e.getMessage());
            return new Result(step.equals("unsure") ? "bad" : step, e.getMessage());
        } catch (Exception e) {
            return new Result(step.equals("ok") || step.equals("unsure") ? step : "net", String.valueOf(e.getMessage()));
        }
    }

    private void write(String s) throws IOException { out.write(s.getBytes(StandardCharsets.US_ASCII)); out.flush(); }

    private void say(String line, int want) throws IOException { write(line + "\r\n"); reply(want); }

    /** Liest eine (auch mehrzeilige) Antwort; want = erwartete erste Ziffer. */
    private void reply(int want) throws IOException {
        String l;
        do {
            l = in.readLine();
            if (l == null || l.length() < 3) throw new IOException("Verbindung beendet");
        } while (l.length() > 3 && l.charAt(3) == '-');
        int code;
        try { code = Integer.parseInt(l.substring(0, 3)); } catch (NumberFormatException e) { throw new IOException("Unerwartete Antwort"); }
        if (code / 100 != want) throw new Refused(code, l);
    }

    private static String b64(String s) { return Base64.encodeToString(s.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP); }

    /** Betreff in kurzen Stücken, weil ein kodiertes Wort höchstens 75 Zeichen lang sein darf. */
    private static String header(String s) {
        StringBuilder o = new StringBuilder(), part = new StringBuilder();
        int bytes = 0;
        for (int i = 0; i < s.length(); ) {
            int c = s.codePointAt(i);
            String ch = new String(Character.toChars(c));
            int n = ch.getBytes(StandardCharsets.UTF_8).length;
            if (bytes + n > 42) { o.append("=?UTF-8?B?").append(b64(part.toString())).append("?=\r\n "); part.setLength(0); bytes = 0; }
            part.append(ch); bytes += n; i += Character.charCount(c);
        }
        return o.append("=?UTF-8?B?").append(b64(part.toString())).append("?=").toString();
    }

    private static String message(String from, String to, String subject, String text) {
        String body = b64(text.replace("\r", "").replace("\n", "\r\n")).replaceAll("(.{76})", "$1\r\n");
        return "From: PlanMyFamily <" + from + ">\r\nTo: <" + to + ">\r\nSubject: " + header(subject)
                + "\r\nDate: " + new SimpleDateFormat("EEE, d MMM yyyy HH:mm:ss Z", Locale.US).format(new Date())
                + "\r\nMessage-ID: <" + UUID.randomUUID() + from.substring(from.indexOf('@')) + ">"
                + "\r\nAuto-Submitted: auto-generated\r\nMIME-Version: 1.0\r\nContent-Type: text/plain; charset=UTF-8\r\nContent-Transfer-Encoding: base64\r\n\r\n" + body;
    }
}
