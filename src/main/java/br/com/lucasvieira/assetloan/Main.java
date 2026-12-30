package br.com.lucasvieira.assetloan;

import com.sun.net.httpserver.HttpServer;
import br.com.lucasvieira.assetloan.http.AssetLoanHandler;
import br.com.lucasvieira.assetloan.repository.JdbcAssetLoanRepository;
import br.com.lucasvieira.assetloan.service.AssetLoanService;
import java.net.InetSocketAddress;
import java.time.LocalDate;
import java.util.concurrent.Executors;

/**
 * Ponto de entrada. Configuracao por variaveis de ambiente:
 * DB_URL, DB_USER, DB_PASSWORD e PORT (ver .env.example).
 */
public class Main {
    public static void main(String[] args) throws Exception {
        String dbUrl = env("DB_URL", "jdbc:postgresql://localhost:5432/asset_loan");
        String dbUser = env("DB_USER", "app_user");
        String dbPassword = env("DB_PASSWORD", "app_password");
        int port = Integer.parseInt(env("PORT", "8082"));

        var repository = new JdbcAssetLoanRepository(dbUrl, dbUser, dbPassword);
        var service = new AssetLoanService(repository, LocalDate::now);
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", new AssetLoanHandler(service));
        server.setExecutor(Executors.newFixedThreadPool(4));
        server.start();
        System.out.println("asset_loan ouvindo em http://localhost:" + port + "  (GET /health)");
    }
    private static String env(String name, String fallback) {
        String v = System.getenv(name);
        return v == null || v.isBlank() ? fallback : v;
    }
}
