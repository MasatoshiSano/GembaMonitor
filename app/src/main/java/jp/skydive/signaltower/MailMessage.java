package jp.skydive.signaltower;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Pattern;

/** Validated envelope and notification text, independent of any network connection. */
final class MailMessage {
    private static final Pattern ADDRESS = Pattern.compile("[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9](?:[A-Za-z0-9.-]*[A-Za-z0-9])?\\.[A-Za-z]{2,63}");
    final List<String> recipients;
    final String subject;
    final String body;

    private MailMessage(List<String> recipients, String subject, String body) {
        this.recipients = recipients;
        this.subject = subject;
        this.body = body;
    }

    static boolean validAddress(String address) {
        return address != null && address.length() <= 254 && ADDRESS.matcher(address).matches();
    }

    static String senderAddress(String account, String alias) {
        if (!validAddress(account)) throw new IllegalArgumentException("Invalid SMTP account");
        String address = alias.isEmpty() ? account : alias;
        if (!validAddress(address)) throw new IllegalArgumentException("Invalid sender address");
        return address;
    }

    static boolean validSenderName(String name) {
        if (name == null || name.length() > 80) return false;
        for (int i = 0; i < name.length(); i++) {
            if (Character.isISOControl(name.charAt(i))) return false;
        }
        return true;
    }

    static MailMessage create(String machine, int state, String recipients, String subject, String body) {
        if (state < 0 || state > 26) throw new IllegalArgumentException("Invalid notification state");
        return create(machine, state, Detector.label(state), recipients, subject, body);
    }

    static MailMessage create(String machine, int state, String stateText, String recipients, String subject, String body) {
        if (state < 0 || state > 242 || stateText == null || stateText.isEmpty()) throw new IllegalArgumentException("Invalid notification state");
        List<String> addresses=recipientList(recipients);
        if (addresses.isEmpty() || addresses.size() > 50) throw new IllegalArgumentException("No recipients or too many recipients");
        String finalSubject = subject.trim().isEmpty() ? machine + " " + stateText : expand(subject, machine, stateText);
        finalSubject = finalSubject.replace('\r', ' ').replace('\n', ' ');
        String finalBody = body.trim().isEmpty() ? machine + "\n" + stateText : expand(body, machine, stateText);
        if (finalSubject.length() > 500 || finalBody.length() > 30000) throw new IllegalArgumentException("Message is too long");
        return new MailMessage(addresses, finalSubject, finalBody);
    }

    static List<String> recipientList(String recipients) {
        LinkedHashSet<String> addresses = new LinkedHashSet<>();
        for (String value : recipients.split("[,;\\r\\n]+")) {
            String address = value.trim();
            if (address.isEmpty()) continue;
            if (!validAddress(address)) throw new IllegalArgumentException("Invalid recipient");
            addresses.add(address);
        }
        return new ArrayList<>(addresses);
    }

    private static String expand(String template, String machine, String state) {
        return template.replace("{machine}", machine).replace("{state}", state);
    }
}
