package fr.astor.hades;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import java.nio.charset.StandardCharsets;

/** Separate encrypted stores; no shared agent key or automatic cross-agent reads. */
public final class AgentMemory {
    public enum Agent { ASTOR, HADES }
    private final android.content.SharedPreferences store;
    private final String alias;
    public AgentMemory(Context context, Agent agent) {
        alias = "dualcore.memory.v1." + agent.name();
        store = context.getSharedPreferences(alias, Context.MODE_PRIVATE);
    }
    private SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (!ks.containsAlias(alias)) {
            KeyGenerator gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            gen.init(new KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            gen.generateKey();
        }
        return (SecretKey) ks.getKey(alias, null);
    }
    public synchronized String read() throws Exception {
        String value = store.getString("memory", "");
        if (value.isEmpty()) return "";
        String[] parts = value.split(":", 2);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)));
        return new String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), StandardCharsets.UTF_8);
    }
    public synchronized void append(String entry) throws Exception {
        String combined = read() + "\n" + entry;
        if (combined.length() > 4000) combined = combined.substring(combined.length() - 4000);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key());
        String value = Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP) + ":" +
            Base64.encodeToString(cipher.doFinal(combined.getBytes(StandardCharsets.UTF_8)), Base64.NO_WRAP);
        if (!store.edit().putString("memory", value).commit()) throw new java.io.IOException("Memory write failed");
    }
    public synchronized void clear() {
        if (!store.edit().clear().commit()) throw new IllegalStateException("Memory clear failed");
    }
}
