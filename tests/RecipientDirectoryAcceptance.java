package jp.skydive.signaltower;

import java.util.Arrays;
import java.util.List;

public final class RecipientDirectoryAcceptance {
    private static void check(boolean result,String message){if(!result)throw new AssertionError(message);}

    public static void main(String[] args){
        RecipientDirectory directory=new RecipientDirectory();
        directory.learnLegacy("first@example.invalid, bad email,second@example.invalid\nfirst@example.invalid");
        check(directory.addresses().equals(Arrays.asList("first@example.invalid","second@example.invalid")),"legacy valid recipients are migrated and deduplicated");
        List<String> current=MailMessage.recipientList("second@example.invalid, third@example.invalid");
        check(directory.choices(current).equals(Arrays.asList("first@example.invalid","second@example.invalid","third@example.invalid")),"choice list retains manually entered addresses");
        directory.addAll(current);
        check(directory.addresses().size()==3,"previously used recipients become reusable");
        directory.remove("second@example.invalid");
        check(current.contains("second@example.invalid")&&!directory.addresses().contains("second@example.invalid"),"removing an address from the book does not change existing rule recipients");
        try{directory.addAll(Arrays.asList("valid@example.invalid","invalid"));throw new AssertionError("Invalid address accepted");}catch(IllegalArgumentException expected){}
        check(!directory.addresses().contains("valid@example.invalid"),"invalid registration does not partially persist");
        check(MailMessage.recipientList("").isEmpty(),"empty selection allowed before rule save");
        System.out.println("PASS: previous-recipient migration, multiple selection choices, deduplication, independent removal and validation");
    }
}
