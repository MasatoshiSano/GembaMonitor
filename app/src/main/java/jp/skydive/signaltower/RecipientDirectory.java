package jp.skydive.signaltower;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/** On-device reusable notification recipients, independent of individual notification rules. */
final class RecipientDirectory {
    private final LinkedHashSet<String> saved=new LinkedHashSet<>();

    void addAll(List<String> addresses){
        for(String address:addresses)if(!MailMessage.validAddress(address))throw new IllegalArgumentException("Invalid recipient");
        saved.addAll(addresses);
    }
    void learnLegacy(String text){
        for(String piece:text.split("[,;\\r\\n]+")){
            String address=piece.trim();if(MailMessage.validAddress(address))saved.add(address);
        }
    }
    void remove(String address){saved.remove(address);}
    List<String> addresses(){return new ArrayList<>(saved);}
    List<String> choices(List<String> current){
        LinkedHashSet<String> result=new LinkedHashSet<>(saved);result.addAll(current);return new ArrayList<>(result);
    }
}
