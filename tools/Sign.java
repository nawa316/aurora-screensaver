import com.android.apksig.ApkSigner;

import java.io.File;
import java.io.FileInputStream;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Minimal APK signer (v1 + v2 + v3) using Google's apksig library.
 *
 * usage: Sign <in.apk> <out.apk> <keystore> <storepass> <keypass> <alias>
 */
public final class Sign {
    public static void main(String[] args) throws Exception {
        if (args.length < 6) {
            System.err.println("usage: Sign <in.apk> <out.apk> <keystore> <storepass> <keypass> <alias>");
            System.exit(2);
        }
        File input = new File(args[0]);
        File output = new File(args[1]);
        char[] storePass = args[3].toCharArray();
        char[] keyPass = args[4].toCharArray();
        String alias = args[5];

        KeyStore ks = KeyStore.getInstance("JKS");
        try (FileInputStream fis = new FileInputStream(args[2])) {
            ks.load(fis, storePass);
        }
        PrivateKey key = (PrivateKey) ks.getKey(alias, keyPass);
        X509Certificate cert = (X509Certificate) ks.getCertificate(alias);
        if (key == null || cert == null) {
            throw new IllegalStateException("Alias not found: " + alias);
        }

        ApkSigner.SignerConfig signerConfig =
                new ApkSigner.SignerConfig.Builder(alias, key, Collections.singletonList(cert)).build();
        List<ApkSigner.SignerConfig> configs = new ArrayList<ApkSigner.SignerConfig>();
        configs.add(signerConfig);

        ApkSigner signer = new ApkSigner.Builder(configs)
                .setInputApk(input)
                .setOutputApk(output)
                .setV1SigningEnabled(true)
                .setV2SigningEnabled(true)
                .setV3SigningEnabled(true)
                .build();
        signer.sign();
        System.out.println("Signed -> " + output.getAbsolutePath());
    }
}
