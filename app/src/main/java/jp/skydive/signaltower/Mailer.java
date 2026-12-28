package jp.skydive.signaltower;

import android.os.Build;
import android.util.Base64;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

final class Mailer {
    private static final String HOST = "smtp.gmail.com";
    private static final int PORT = 465;
    volatile String account = "", password = "", result = "送信履歴なし";
    volatile String fromAlias = "", senderName = "シグナルタワー（自動通知）";
    volatile boolean enabled;
    private final ThreadPoolExecutor worker = new ThreadPoolExecutor(
        1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<Runnable>(32));
    private volatile Socket activeConnection;
    private final AtomicBoolean testInProgress = new AtomicBoolean();
    private volatile boolean closed;

    boolean configured() {
        return MailMessage.validAddress(account) && !password.isEmpty()
            && (fromAlias.isEmpty() || MailMessage.validAddress(fromAlias)) && MailMessage.validSenderName(senderName);
    }

    String senderLabel() {
        String address = MailMessage.senderAddress(account, fromAlias);
        return senderName.isEmpty() ? address : senderName + " <" + address + ">";
    }

    static String preview(String machine, int state, Store.Rule rule) {
        return preview(machine,state,Detector.label(state),rule);
    }

    static String preview(String machine, int state, String stateText, Store.Rule rule) {
        try {
            MailMessage message = MailMessage.create(machine, state, stateText, rule.recipients, rule.subject, rule.body);
            return "宛先：" + android.text.TextUtils.join(", ", message.recipients) + "\n件名：" + message.subject + "\n\n" + message.body;
        } catch (IllegalArgumentException exception) {
            return "宛先、件名、本文の設定を確認してください。";
        }
    }

    void send(String machine, int state, Store.Rule rule) {
        send(machine,state,Detector.label(state),rule);
    }

    void send(String machine, int state, String stateText, Store.Rule rule) {
        if (!enabled) return;
        queue(machine, state, stateText, rule, false);
    }

    /** One expressly confirmed message to one recipient, with automatic delivery disabled. */
    void sendTest(String machine, int state, String stateText, Store.Rule rule) {
        if (enabled) {
            result = "自動送信を無効にしてからテストしてください";
            return;
        }
        queue(machine, state, stateText, rule, true);
    }

    private void queue(String machine, int state, String stateText, Store.Rule rule, boolean test) {
        if (closed) return;
        final String login = account, credential = password, alias = fromAlias, name = senderName;
        final String sender;
        try {
            sender = MailMessage.senderAddress(login, alias);
        } catch (IllegalArgumentException exception) {
            result = "送信失敗：SMTP の設定を確認してください";
            return;
        }
        if (credential.isEmpty() || !MailMessage.validSenderName(name)) {
            result = "送信失敗：SMTP の設定を確認してください";
            return;
        }
        final MailMessage message;
        try {
            message = MailMessage.create(machine, state, stateText, rule.recipients, rule.subject, rule.body);
        } catch (IllegalArgumentException exception) {
            result = "送信失敗：通知先または文面の設定を確認してください";
            return;
        }
        if (test && message.recipients.size() != 1) {
            result = "テスト送信の宛先は1件指定してください";
            return;
        }
        if (test && !testInProgress.compareAndSet(false, true)) {
            result = "テスト送信処理中です";
            return;
        }
        if (test) result = "テスト送信中…";
        try {
            worker.execute(() -> {
                try {
                    if (!canSend(login, credential, alias, name, test)) {
                        if (test) result = "テスト送信は設定変更により中止されました";
                        return;
                    }
                    deliver(login, credential, alias, name, sender, message, test);
                    result = (test ? "テスト送信成功：" : "送信成功：") + machine + " / " + stateText;
                } catch (Exception exception) {
                    result = (test ? "テスト送信を確認できませんでした：" : "送信を確認できませんでした：") + "通信・アプリパスワード・送信元・宛先を確認してください";
                } finally {
                    if (test) testInProgress.set(false);
                }
            });
        } catch (RejectedExecutionException exception) {
            if (test) testInProgress.set(false);
            result = "送信保留上限：今回の通知を送信できませんでした";
        }
    }

    private boolean canSend(String login, String credential, String alias, String name, boolean test) {
        return !closed && (test ? !enabled : enabled) && login.equals(account) && credential.equals(password)
            && alias.equals(fromAlias) && name.equals(senderName);
    }

    private void deliver(String login, String credential, String alias, String name, String sender, MailMessage message, boolean test) throws IOException {
        SSLSocketFactory factory = (SSLSocketFactory) SSLSocketFactory.getDefault();
        try (Socket connection = new Socket()) {
            activeConnection = connection;
            if (!canSend(login, credential, alias, name, test)) throw new IOException("Disabled or settings changed");
            connection.connect(new InetSocketAddress(HOST, PORT), 10000);
            connection.setSoTimeout(10000);
            try (SSLSocket socket = (SSLSocket) factory.createSocket(connection, HOST, PORT, true)) {
                socket.setSoTimeout(10000);
                if (Build.VERSION.SDK_INT >= 24) {
                    SSLParameters parameters = socket.getSSLParameters();
                    parameters.setEndpointIdentificationAlgorithm("HTTPS");
                    socket.setSSLParameters(parameters);
                }
                socket.startHandshake();
                if (Build.VERSION.SDK_INT < 24 && !HttpsURLConnection.getDefaultHostnameVerifier().verify(HOST, socket.getSession())) {
                    throw new IOException("TLS hostname mismatch");
                }
                BufferedReader input = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
                BufferedWriter output = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.US_ASCII));
                expect(input, 220);
                command(output, input, "EHLO signal-tower-monitor", 250);
                command(output, input, "AUTH LOGIN", 334);
                command(output, input, base64(login), 334);
                command(output, input, base64(credential), 235);
                command(output, input, "MAIL FROM:<" + sender + ">", 250);
                for (String recipient : message.recipients) command(output, input, "RCPT TO:<" + recipient + ">", 250, 251);
                if (!canSend(login, credential, alias, name, test)) throw new IOException("Disabled or settings changed");
                command(output, input, "DATA", 354);
                if (name.isEmpty()) writeLine(output, "From: <" + sender + ">");
                else writeEncodedHeader(output, "From: ", name, " <" + sender + ">");
                for (int i = 0; i < message.recipients.size(); i++) {
                    String prefix = i == 0 ? "To: " : " ";
                    String suffix = i + 1 < message.recipients.size() ? "," : "";
                    writeLine(output, prefix + "<" + message.recipients.get(i) + ">" + suffix);
                }
                writeLine(output, "Date: " + new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US).format(new Date()));
                writeSubject(output, message.subject);
                writeLine(output, "MIME-Version: 1.0");
                writeLine(output, "Content-Type: text/plain; charset=UTF-8");
                writeLine(output, "Content-Transfer-Encoding: base64");
                writeLine(output, "");
                String encodedBody = base64(message.body.replace("\r\n", "\n").replace('\r', '\n').replace("\n", "\r\n"));
                for (int start = 0; start < encodedBody.length(); start += 76) {
                    writeLine(output, encodedBody.substring(start, Math.min(start + 76, encodedBody.length())));
                }
                writeLine(output, ".");
                output.flush();
                expect(input, 250);
                try { command(output, input, "QUIT", 221); } catch (IOException ignored) { /* message already accepted */ }
            }
        } finally {
            activeConnection = null;
        }
    }

    private static String base64(String value) {
        return Base64.encodeToString(value.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
    }

    private static void writeSubject(BufferedWriter output, String subject) throws IOException {
        writeEncodedHeader(output, "Subject: ", subject, "");
    }

    private static void writeEncodedHeader(BufferedWriter output, String prefix, String value, String suffix) throws IOException {
        StringBuilder segment = new StringBuilder();
        int segmentBytes = 0;
        for (int i = 0; i < value.length();) {
            int codePoint = value.codePointAt(i);
            String character = new String(Character.toChars(codePoint));
            int size = character.getBytes(StandardCharsets.UTF_8).length;
            if (segmentBytes + size > 36) {
                writeLine(output, prefix + "=?UTF-8?B?" + base64(segment.toString()) + "?=");
                prefix = " ";
                segment.setLength(0);
                segmentBytes = 0;
            }
            segment.append(character);
            segmentBytes += size;
            i += Character.charCount(codePoint);
        }
        writeLine(output, prefix + "=?UTF-8?B?" + base64(segment.toString()) + "?=" + suffix);
    }

    private static void writeLine(BufferedWriter output, String line) throws IOException {
        output.write(line);
        output.write("\r\n");
    }

    private static void command(BufferedWriter output, BufferedReader input, String line, int... accepted) throws IOException {
        writeLine(output, line);
        output.flush();
        expect(input, accepted);
    }

    private static void expect(BufferedReader input, int... accepted) throws IOException {
        for (int lines = 0; lines < 64; lines++) {
            String reply = input.readLine();
            if (reply == null || reply.length() < 3) throw new IOException("Invalid SMTP response");
            int code;
            try { code = Integer.parseInt(reply.substring(0, 3)); }
            catch (NumberFormatException exception) { throw new IOException("Invalid SMTP response"); }
            if (reply.length() > 3 && reply.charAt(3) == '-') continue;
            for (int expected : accepted) if (code == expected) return;
            throw new IOException("SMTP request rejected");
        }
        throw new IOException("SMTP response too long");
    }

    void close() {
        closed = true;
        enabled = false;
        password = "";
        worker.shutdownNow();
        Socket connection = activeConnection;
        if (connection != null) try { connection.close(); } catch (IOException ignored) { }
    }
}
