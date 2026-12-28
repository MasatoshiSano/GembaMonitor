package jp.skydive.signaltower;

import java.util.Arrays;

public final class MailMessageAcceptance {
    private static void check(boolean condition, String context) {
        if (!condition) throw new AssertionError(context);
    }

    private static void rejected(String recipients) {
        try {
            MailMessage.create("Machine A", 18, recipients, "", "");
            throw new AssertionError("Invalid recipients were accepted");
        } catch (IllegalArgumentException expected) { }
    }

    public static void main(String[] args) {
        MailMessage fault = MailMessage.create("Machine A", Detector.combine(Detector.BLINK, Detector.OFF, Detector.OFF),
            "maintenance@example.invalid, supervisor@example.invalid, maintenance@example.invalid",
            "{machine} trouble", "Current state: {state}");
        check(fault.recipients.equals(Arrays.asList("maintenance@example.invalid", "supervisor@example.invalid")), "multiple deduplicated recipients");
        check(fault.subject.equals("Machine A trouble"), "machine template");
        check(fault.body.contains(Detector.label(18)), "combined state template");
        MailMessage restored = MailMessage.create("Machine B", 1, "operator@example.invalid", "", "");
        check(restored.recipients.size() == 1 && restored.subject.contains("Machine B") && restored.body.contains(Detector.label(1)), "independent restored rule and default text");
        String fiveLamps = "1:青点滅 / 2:白点滅 / 3:青点滅 / 4:緑点滅 / 5:赤点滅";
        MailMessage five = MailMessage.create("Machine C", 242, fiveLamps, "operator@example.invalid", "{machine}", "{state}");
        check(five.body.equals(fiveLamps), "five-lamp combination and repeated colors preserved in email");
        MailMessage safe = MailMessage.create("Machine\nBcc: bad", 0, "operator@example.invalid", "{machine}\r\nBcc: test", "");
        check(!safe.subject.contains("\r") && !safe.subject.contains("\n"), "header line breaks removed");
        rejected("");
        rejected("invalid-address");
        rejected("operator@example.invalid\nRCPT TO:<other@example.invalid>");
        check(MailMessage.senderAddress("account@example.invalid", "").equals("account@example.invalid"), "default sender is the login account");
        check(MailMessage.senderAddress("account@example.invalid", "noreply@example.invalid").equals("noreply@example.invalid"), "verified alias can differ from login account");
        try {
            MailMessage.senderAddress("account@example.invalid", "noreply@example.invalid\r\nBcc: intruder@example.invalid");
            throw new AssertionError("Sender header injection was accepted");
        } catch (IllegalArgumentException expected) { }
        check(MailMessage.validSenderName("シグナルタワー（自動通知）"), "Japanese display name");
        check(MailMessage.validSenderName(""), "optional display name");
        check(!MailMessage.validSenderName("Signal Tower\r\nBcc: test"), "sender header control characters rejected");
        System.out.println("PASS: offline email formatting, state/machine templates, multi-recipient validation; no mail sent");
    }
}
