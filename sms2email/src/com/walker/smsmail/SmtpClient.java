package com.walker.smsmail;

import android.util.Base64;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * Minimal SMTP sender. Port 465 uses TLS from the first byte; any other port
 * connects in plain text and must upgrade with STARTTLS before logging in.
 */
final class SmtpClient {
    private static final int CONNECT_TIMEOUT_MS = 10000;
    private static final int READ_TIMEOUT_MS = 15000;

    private Socket socket;
    private BufferedReader in;
    private OutputStream out;

    static void send(Config cfg, String subject, String text) throws IOException {
        new SmtpClient().doSend(cfg, subject, text);
    }

    private void doSend(Config cfg, String subject, String text) throws IOException {
        List<String> recipients = splitAddresses(cfg.to);
        if (recipients.isEmpty()) throw new IOException("沒有收件信箱");

        socket = new Socket();
        try {
            socket.connect(new InetSocketAddress(cfg.host, cfg.port), CONNECT_TIMEOUT_MS);
            socket.setSoTimeout(READ_TIMEOUT_MS);

            if (cfg.port == 465) {
                upgradeToTls(cfg.host, cfg.port);
                expect(220);
                command("EHLO localhost", 250);
            } else {
                attach();
                expect(220);
                command("EHLO localhost", 250);
                command("STARTTLS", 220);
                upgradeToTls(cfg.host, cfg.port);
                command("EHLO localhost", 250);
            }

            command("AUTH LOGIN", 334);
            command(b64(cfg.user), 334);
            try {
                command(b64(cfg.effectivePassword()), 235);
            } catch (IOException e) {
                throw new IOException("登入失敗（帳號或密碼錯誤）: " + e.getMessage());
            }

            command("MAIL FROM:<" + cfg.user + ">", 250);
            for (String rcpt : recipients) {
                command("RCPT TO:<" + rcpt + ">", 250);
            }
            command("DATA", 354);
            write(buildMessage(cfg.user, recipients, subject, text));
            command(".", 250);
            try {
                command("QUIT", 221);
            } catch (IOException ignored) {
                // The message is already accepted; a sloppy goodbye does not matter.
            }
        } finally {
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
    }

    private void upgradeToTls(String host, int port) throws IOException {
        SSLSocketFactory factory = (SSLSocketFactory) SSLSocketFactory.getDefault();
        SSLSocket ssl = (SSLSocket) factory.createSocket(socket, host, port, true);
        // Without this the handshake checks the certificate chain but not that it belongs to this host.
        SSLParameters params = ssl.getSSLParameters();
        params.setEndpointIdentificationAlgorithm("HTTPS");
        ssl.setSSLParameters(params);
        ssl.setSoTimeout(READ_TIMEOUT_MS);
        ssl.startHandshake();
        socket = ssl;
        attach();
    }

    private void attach() throws IOException {
        in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        out = socket.getOutputStream();
    }

    private void command(String line, int expectedCode) throws IOException {
        write(line + "\r\n");
        expect(expectedCode);
    }

    private void write(String s) throws IOException {
        out.write(s.getBytes(StandardCharsets.UTF_8));
        out.flush();
    }

    /** Reads one (possibly multi-line) reply and fails unless it carries the expected code. */
    private void expect(int code) throws IOException {
        String line;
        do {
            line = in.readLine();
            if (line == null) throw new IOException("伺服器中斷連線");
        } while (line.length() >= 4 && line.charAt(3) == '-');
        if (!line.startsWith(String.valueOf(code))) {
            throw new IOException(line);
        }
    }

    private static String buildMessage(String from, List<String> to, String subject, String text) {
        String domain = from.contains("@") ? from.substring(from.indexOf('@') + 1) : "localhost";
        StringBuilder toHeader = new StringBuilder();
        for (String addr : to) {
            if (toHeader.length() > 0) toHeader.append(", ");
            toHeader.append('<').append(addr).append('>');
        }
        String date = new SimpleDateFormat("EEE, d MMM yyyy HH:mm:ss Z", Locale.US).format(new Date());
        return "From: <" + from + ">\r\n"
                + "To: " + toHeader + "\r\n"
                + "Subject: " + encodeHeader(subject) + "\r\n"
                + "Date: " + date + "\r\n"
                + "Message-ID: <" + UUID.randomUUID() + "@" + domain + ">\r\n"
                + "MIME-Version: 1.0\r\n"
                + "Content-Type: text/plain; charset=UTF-8\r\n"
                + "Content-Transfer-Encoding: base64\r\n"
                + "\r\n"
                + Base64.encodeToString(text.getBytes(StandardCharsets.UTF_8), Base64.CRLF);
    }

    /** RFC 2047 encoded-words, split so no header line grows past the length limit. */
    private static String encodeHeader(String s) {
        StringBuilder sb = new StringBuilder();
        int i = 0;
        while (i < s.length()) {
            int end = Math.min(s.length(), i + 10);
            if (end < s.length() && Character.isHighSurrogate(s.charAt(end - 1))) end--;
            if (sb.length() > 0) sb.append("\r\n ");
            sb.append("=?UTF-8?B?").append(b64(s.substring(i, end))).append("?=");
            i = end;
        }
        return sb.toString();
    }

    private static String b64(String s) {
        return Base64.encodeToString(s.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
    }

    static List<String> splitAddresses(String raw) {
        List<String> list = new ArrayList<String>();
        for (String part : raw.split("[,;\\s]+")) {
            // Angle brackets and control characters would let a value break out of the SMTP command.
            String addr = part.replaceAll("[<>\\p{Cntrl}]", "");
            if (addr.length() > 0) list.add(addr);
        }
        return list;
    }
}
