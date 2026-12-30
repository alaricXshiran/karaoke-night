import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Signs a release bundle for Google Play. Run it with the Java that comes with Android Studio:
 *   java release/SignRelease.java path/to/micaroki-release-unsigned.aab
 * The first run creates the upload key in your user folder, outside this repository.
 * Java's own tools ask for the password, so it is never saved or shown by this script.
 */
public class SignRelease {
    static final Path KEY = Path.of(System.getProperty("user.home"), "Micaroki-upload-key", "micaroki-upload.jks");
    static final String ALIAS = "upload";

    public static void main(String[] a) throws Exception {
        try {
            sign(a);
        } catch (IllegalStateException e) {
            System.err.println("\n" + e.getMessage());
            System.exit(1);
        }
    }

    static void sign(String[] a) throws Exception {
        if (a.length != 1 || !a[0].endsWith(".aab") || !Files.isRegularFile(Path.of(a[0])))
            stop("Give the path of the .aab file to sign.");
        Path in = Path.of(a[0]).toAbsolutePath();
        Path out = in.resolveSibling(in.getFileName().toString().replaceFirst("(-unsigned)?\\.aab$", "-signed.aab"));
        if (Files.exists(out)) stop(out + " already exists. Move or delete it first.");

        if (!Files.exists(KEY)) {
            Files.createDirectories(KEY.getParent());
            System.out.println("Creating your upload key. Choose a strong password and save it in a password manager.");
            run("keytool", "-genkeypair", "-keystore", KEY.toString(), "-storetype", "PKCS12", "-alias", ALIAS,
                    "-keyalg", "RSA", "-keysize", "4096", "-validity", "10000", "-dname", "CN=Micaroki upload key");
            System.out.println("Key saved to " + KEY + "\nBack up this file and its password now.\n");
        }
        System.out.println("Signing. Enter the password of your upload key.");
        try {
            run("jarsigner", "-keystore", KEY.toString(), "-sigalg", "SHA256withRSA", "-digestalg", "SHA-256",
                    "-signedjar", out.toString(), in.toString(), ALIAS);
            run("jarsigner", "-verify", out.toString());
        } catch (IllegalStateException e) {
            Files.deleteIfExists(out);
            throw e;
        }
        System.out.println("\nReady to upload: " + out);
    }

    static void run(String tool, String... args) throws Exception {
        String exe = File.separatorChar == '\\' ? tool + ".exe" : tool;
        Path p = Path.of(System.getProperty("java.home"), "bin", exe);
        if (!Files.exists(p)) stop(p + " is missing. Use the Java in Android Studio's jbr folder, or a full JDK.");
        List<String> c = new ArrayList<>(List.of(p.toString()));
        c.addAll(List.of(args));
        int code = new ProcessBuilder(c).inheritIO().start().waitFor();
        if (code != 0) stop(tool + " failed. Nothing was signed.");
    }

    static void stop(String why) { throw new IllegalStateException(why); }
}
