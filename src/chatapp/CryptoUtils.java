package chatapp;

import javax.crypto.*;
import javax.crypto.spec.*;
import java.security.*;
import java.security.spec.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.security.interfaces.ECPublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.security.spec.ECPoint;


public class CryptoUtils {
    private static final String CURVE = "secp256r1";
    private static final String HMAC_ALG = "HmacSHA256";
    private static final int AES_KEY_LEN_BYTES = 32; 

    public static KeyPair generateECDHKeyPair() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("EC");
        kpg.initialize(new ECGenParameterSpec(CURVE));
        return kpg.generateKeyPair();
    }

    public static SecretKey deriveSharedSecret(PrivateKey privKey,byte[] localPubBytes, byte[] peerPubBytes) throws Exception {

        PublicKey peerPub;
        try {
            KeyFactory kf = KeyFactory.getInstance("EC");
            X509EncodedKeySpec pkSpec = new X509EncodedKeySpec(peerPubBytes);
            peerPub = kf.generatePublic(pkSpec);
            
            if (!(peerPub instanceof ECPublicKey)) {
                throw new IllegalArgumentException("Khóa đối tác không phải là khóa công khai EC");
            }
            ECPublicKey ecPub = (ECPublicKey) peerPub;
            ECPoint w = ecPub.getW();
            if (w == null) throw new IllegalArgumentException("Điểm khóa công khai EC không hợp lệ");
            
            if (w.getAffineX() == null || w.getAffineY() == null) throw new IllegalArgumentException("Tọa độ khóa công khai EC không hợp lệ");
        } catch (Exception e) {
            throw new IllegalArgumentException("Mã hóa khóa công khai đối tác không hợp lệ", e);
        }

        KeyAgreement ka = KeyAgreement.getInstance("ECDH");
        ka.init(privKey);
        ka.doPhase(peerPub, true);
        byte[] z = ka.generateSecret(); 
        
        if (localPubBytes == null || localPubBytes.length == 0)
            throw new IllegalStateException("Người gọi phải cung cấp các byte khóa công khai cục bộ");

        byte[] a = localPubBytes;
        byte[] b = peerPubBytes;
        byte[] concat;
        if (compareByteArraysUnsigned(a, b) <= 0) {
            concat = concat(a, b);
        } else {
            concat = concat(b, a);
        }
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        byte[] salt = sha.digest(concat);

        // 4) HKDF-Extract và HKDF-Expand
        byte[] prk = hkdfExtract(salt, z); // khóa giả ngẫu nhiên
        byte[] okm = hkdfExpand(prk, "AES-GCM key".getBytes(StandardCharsets.UTF_8), AES_KEY_LEN_BYTES);

        return new SecretKeySpec(okm, "AES");
    }

    private static byte[] getPublicBytesFromPrivate(PrivateKey priv) {
        try {

            return null;
        } catch (Exception e) {
            return null;
        }
    }

    private static byte[] hkdfExtract(byte[] salt, byte[] ikm) throws Exception {
        Mac mac = Mac.getInstance(HMAC_ALG);
        if (salt == null || salt.length == 0) {
            salt = new byte[mac.getMacLength()]; // các byte 0
        }
        SecretKeySpec keySpec = new SecretKeySpec(salt, HMAC_ALG);
        mac.init(keySpec);
        return mac.doFinal(ikm);
    }

    // HKDF-Expand(PRK, info, L)
    private static byte[] hkdfExpand(byte[] prk, byte[] info, int L) throws Exception {
        Mac mac = Mac.getInstance(HMAC_ALG);
        SecretKeySpec prkKey = new SecretKeySpec(prk, HMAC_ALG);
        mac.init(prkKey);

        int hashLen = mac.getMacLength();
        int n = (int) Math.ceil((double) L / hashLen);
        if (n > 255) throw new IllegalArgumentException("Không thể mở rộng thành hơn 255 khối");

        byte[] okm = new byte[L];
        byte[] previous = new byte[0];
        int copied = 0;
        for (int i = 1; i <= n; i++) {
            mac.reset();
            mac.update(previous);
            if (info != null) mac.update(info);
            mac.update((byte) i);
            byte[] t = mac.doFinal();
            int toCopy = Math.min(t.length, L - copied);
            System.arraycopy(t, 0, okm, copied, toCopy);
            copied += toCopy;
            previous = t;
        }
        return okm;
    }

    // hàm tiện ích nối mảng
    private static byte[] concat(byte[] a, byte[] b) {
        byte[] c = new byte[a.length + b.length];
        System.arraycopy(a, 0, c, 0, a.length);
        System.arraycopy(b, 0, c, a.length, b.length);
        return c;
    }

    // so sánh mảng byte theo thứ tự từ điển không dấu
    private static int compareByteArraysUnsigned(byte[] a, byte[] b) {
        int min = Math.min(a.length, b.length);
        for (int i = 0; i < min; i++) {
            int va = a[i] & 0xff;
            int vb = b[i] & 0xff;
            if (va != vb) return Integer.compare(va, vb);
        }
        return Integer.compare(a.length, b.length);
    }

    // Mã hóa AES-GCM (không đổi)
    public static String encryptAESGCM(SecretKey key, String plainText) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        byte[] nonce = new byte[12];
        new SecureRandom().nextBytes(nonce);
        GCMParameterSpec spec = new GCMParameterSpec(128, nonce);
        cipher.init(Cipher.ENCRYPT_MODE, key, spec);
        byte[] cipherText = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));
        byte[] result = new byte[nonce.length + cipherText.length];
        System.arraycopy(nonce, 0, result, 0, nonce.length);
        System.arraycopy(cipherText, 0, result, nonce.length, cipherText.length);
        return Base64.getEncoder().encodeToString(result);
    }

    // Giải mã AES-GCM (không đổi)
    public static String decryptAESGCM(SecretKey key, String base64Cipher) throws Exception {
        byte[] input = Base64.getDecoder().decode(base64Cipher);
        byte[] nonce = Arrays.copyOfRange(input, 0, 12);
        byte[] cipherText = Arrays.copyOfRange(input, 12, input.length);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        GCMParameterSpec spec = new GCMParameterSpec(128, nonce);
        cipher.init(Cipher.DECRYPT_MODE, key, spec);
        byte[] plain = cipher.doFinal(cipherText);
        return new String(plain, StandardCharsets.UTF_8);
    }

    // Hàm tiện ích AES-GCM cho byte[] (cho tập tin - ngữ nghĩa không đổi)
    public static String encryptBytesAESGCMToBase64(SecretKey key, byte[] plainBytes) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        byte[] nonce = new byte[12];
        new SecureRandom().nextBytes(nonce);
        GCMParameterSpec spec = new GCMParameterSpec(128, nonce);
        cipher.init(Cipher.ENCRYPT_MODE, key, spec);
        byte[] cipherText = cipher.doFinal(plainBytes);
        byte[] result = new byte[nonce.length + cipherText.length];
        System.arraycopy(nonce, 0, result, 0, nonce.length);
        System.arraycopy(cipherText, 0, result, nonce.length, cipherText.length);
        return Base64.getEncoder().encodeToString(result);
    }

    // Hàm tiện ích AES-GCM cho byte[] (cho tập tin - ngữ nghĩa không đổi)
    public static byte[] decryptBytesAESGCMFromBase64(SecretKey key, String base64Cipher) throws Exception {
        byte[] input = Base64.getDecoder().decode(base64Cipher);
        byte[] nonce = Arrays.copyOfRange(input, 0, 12);
        byte[] cipherText = Arrays.copyOfRange(input, 12, input.length);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        GCMParameterSpec spec = new GCMParameterSpec(128, nonce);
        cipher.init(Cipher.DECRYPT_MODE, key, spec);
        return cipher.doFinal(cipherText);
    }
}