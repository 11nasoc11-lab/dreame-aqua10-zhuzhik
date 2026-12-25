package home.zhuzhik.community;
import java.io.*;
import java.util.Base64;
import java.security.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import android.content.*;
import android.security.keystore.*;
import com.google.gson.*;

final class Safe implements Dreame.Vault {
    final SharedPreferences prefs;
    private static final String NAME="zhuzhik.session.v1";
    Safe(Context c){prefs=c.getSharedPreferences("private",Context.MODE_PRIVATE);}
    private SecretKey key()throws Exception{
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(ks.containsAlias(NAME))return (SecretKey)ks.getKey(NAME,null);
        KeyGenerator g=KeyGenerator.getInstance("AES","AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(NAME,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());
        return g.generateKey();
    }
    public void save(JsonObject session)throws Exception{
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key());
        String token=Base64.getEncoder().encodeToString(c.getIV())+"."+Base64.getEncoder().encodeToString(c.doFinal(Dreame.utf(session.toString())));
        if(!prefs.edit().putString("auth",token).commit())throw new IOException();
    }
    JsonObject load()throws Exception{
        String[] parts=prefs.getString("auth","").split("[.]");
        if(parts.length!=2)throw new Dreame.Problem("Войдите в Dreamehome на телефоне.");
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.getDecoder().decode(parts[0])));
        return JsonParser.parseString(new String(c.doFinal(Base64.getDecoder().decode(parts[1])),"UTF-8")).getAsJsonObject();
    }
    void forget()throws Exception{
        prefs.edit().remove("auth").remove("robot").remove("diag").remove("pack").remove("checked").remove("home").remove("last").remove("consent").remove("fault").apply();
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);ks.deleteEntry(NAME);
    }
}
