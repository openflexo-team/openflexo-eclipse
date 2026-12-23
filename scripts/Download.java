import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;

/**
 * java Download.java URL FILE ALGORITHM DIGEST: downloads a file and checks its digest (SHA-256, SHA-512). Used by tools.sh to get the Java
 * and the Maven of the build: the Jenkins agent has a Java 17, but neither curl nor unzip.
 */
public class Download {

	public static void main(String[] args) throws Exception {
		URI url = URI.create(args[0]);
		Path file = Path.of(args[1]);
		HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(30)).build();
		HttpRequest request = HttpRequest.newBuilder(url).timeout(Duration.ofMinutes(10)).build();
		for (int attempt = 1;; attempt++) {
			try {
				int status = http.send(request, HttpResponse.BodyHandlers.ofFile(file)).statusCode();
				if (status != 200) {
					throw new IOException(url + ": HTTP " + status);
				}
				break;
			} catch (IOException e) {
				if (attempt == 3) {
					throw e;
				}
				System.err.println(e + ", new attempt");
				Thread.sleep(5000);
			}
		}
		byte[] digest = MessageDigest.getInstance(args[2]).digest(Files.readAllBytes(file));
		if (!HexFormat.of().formatHex(digest).equals(args[3])) {
			throw new IOException(url + " does not have the expected " + args[2]);
		}
	}
}
