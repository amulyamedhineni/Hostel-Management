import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.*;

public class HostelServer {
    static Map<String, String> sessions = new HashMap<>();

    public static void main(String[] args) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(8000), 0);

        // Routes
        server.createContext("/", new LoginHandler());
        server.createContext("/login", new LoginHandler());
        server.createContext("/signup", new SignupHandler());  // ✅ Create account route
        server.createContext("/signup.html", new FileHandler("signup.html"));
        server.createContext("/index.html", new AuthHandler("index.html"));
        server.createContext("/register", new RegisterHandler());
        server.createContext("/success", new FileHandler("success.html"));
        server.createContext("/logout", new LogoutHandler());
        server.createContext("/view", new ViewHandler());
        server.createContext("/style.css", new FileHandler("style.css"));

        server.setExecutor(null);
        System.out.println("Server running at http://localhost:8000/");
        server.start();
    }

    public static boolean isAuthenticated(HttpExchange exchange) {
        String ip = exchange.getRemoteAddress().getAddress().getHostAddress();
        return sessions.containsKey(ip);
    }

    public static void login(HttpExchange exchange, String username) {
        String ip = exchange.getRemoteAddress().getAddress().getHostAddress();
        sessions.put(ip, username);
    }

    public static void logout(HttpExchange exchange) {
        String ip = exchange.getRemoteAddress().getAddress().getHostAddress();
        sessions.remove(ip);
    }
}

// Load static files like HTML and CSS
class FileHandler implements HttpHandler {
    private final String fileName;

    public FileHandler(String fileName) {
        this.fileName = fileName;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        File file = new File(fileName);
        if (!file.exists()) {
            String notFound = "404 File Not Found";
            exchange.sendResponseHeaders(404, notFound.length());
            exchange.getResponseBody().write(notFound.getBytes());
            exchange.close();
            return;
        }
        byte[] content = Files.readAllBytes(file.toPath());
        exchange.sendResponseHeaders(200, content.length);
        exchange.getResponseBody().write(content);
        exchange.close();
    }
}

// Require login for protected pages
class AuthHandler extends FileHandler {
    public AuthHandler(String fileName) {
        super(fileName);
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!HostelServer.isAuthenticated(exchange)) {
            exchange.getResponseHeaders().set("Location", "/");
            exchange.sendResponseHeaders(302, -1);
            return;
        }
        super.handle(exchange);
    }
}

// Login logic
class LoginHandler implements HttpHandler {
    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if ("POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            String formData = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            Map<String, String> data = parseFormData(formData);
            String username = data.get("username");
            String password = data.get("password");

            File file = new File("data/users.txt");
            boolean isValid = false;

            if (file.exists()) {
                BufferedReader br = new BufferedReader(new FileReader(file));
                String line;
                while ((line = br.readLine()) != null) {
                    String[] parts = line.split(":");
                    if (parts.length == 2 && parts[0].equals(username) && parts[1].equals(password)) {
                        isValid = true;
                        break;
                    }
                }
                br.close();
            }

            if (isValid) {
                HostelServer.login(exchange, username);
                exchange.getResponseHeaders().set("Location", "/index.html");
                exchange.sendResponseHeaders(302, -1);
            } else {
                String response = "<html><body><div class='container'><h2>Invalid Credentials</h2><a href='/'>← Try Again</a></div></body></html>";
                byte[] bytes = response.getBytes();
                exchange.sendResponseHeaders(200, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        } else {
            new FileHandler("login.html").handle(exchange);
        }
        exchange.getResponseBody().close();
    }

    private Map<String, String> parseFormData(String formData) {
        Map<String, String> map = new HashMap<>();
        String[] pairs = formData.split("&");
        for (String pair : pairs) {
            String[] parts = pair.split("=", 2);
            try {
                String key = URLDecoder.decode(parts[0], "UTF-8");
                String value = parts.length > 1 ? URLDecoder.decode(parts[1], "UTF-8") : "";
                map.put(key, value);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
        return map;
    }
}

// Sign up logic
class SignupHandler implements HttpHandler {
    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if ("POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            String formData = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            Map<String, String> data = parseFormData(formData);
            String username = data.get("username");
            String password = data.get("password");

            File file = new File("data/users.txt");
            if (!file.exists()) file.getParentFile().mkdirs();

            BufferedReader br = new BufferedReader(new FileReader(file));
            String line;
            boolean exists = false;
            while ((line = br.readLine()) != null) {
                String[] parts = line.split(":");
                if (parts.length == 2 && parts[0].equals(username)) {
                    exists = true;
                    break;
                }
            }
            br.close();

            if (exists) {
                String response = "<html><body><div class='container'><h2>Username already exists!</h2><a href='/signup.html'>← Try Again</a></div></body></html>";
                byte[] bytes = response.getBytes();
                exchange.sendResponseHeaders(200, bytes.length);
                exchange.getResponseBody().write(bytes);
            } else {
                FileWriter fw = new FileWriter(file, true);
                fw.write(username + ":" + password + "\n");
                fw.close();

                String response = "<html><body><div class='container'><h2>✅ Account Created!</h2><a href='/'>← Go to Login</a></div></body></html>";
                byte[] bytes = response.getBytes();
                exchange.sendResponseHeaders(200, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        } else {
            new FileHandler("signup.html").handle(exchange);
        }

        exchange.getResponseBody().close();
    }

    private Map<String, String> parseFormData(String formData) {
        Map<String, String> map = new HashMap<>();
        String[] pairs = formData.split("&");
        for (String pair : pairs) {
            String[] parts = pair.split("=", 2);
            try {
                String key = URLDecoder.decode(parts[0], "UTF-8");
                String value = parts.length > 1 ? URLDecoder.decode(parts[1], "UTF-8") : "";
                map.put(key, value);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
        return map;
    }
}

// Registration Handler
class RegisterHandler implements HttpHandler {
    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!HostelServer.isAuthenticated(exchange)) {
            exchange.getResponseHeaders().set("Location", "/");
            exchange.sendResponseHeaders(302, -1);
            return;
        }

        if ("POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            String formData = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            Map<String, String> data = parseFormData(formData);
            String timestamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());

            String record = String.format(
                "Name: %s | Roll: %s | Room: %s | Contact: %s | Gender: %s | Mess: %s | Room Type: %s | Room Size: %s | Registered At: %s",
                data.get("name"), data.get("roll"), data.get("room"), data.get("contact"),
                data.get("gender"), data.get("mess"), data.get("roomtype"), data.get("roomsize"), timestamp
            );

            FileWriter fw = new FileWriter("data/students.txt", true);
            fw.write(record + "\n");
            fw.close();

            exchange.getResponseHeaders().set("Location", "/success");
            exchange.sendResponseHeaders(302, -1);
        }
    }

    private Map<String, String> parseFormData(String formData) {
        Map<String, String> map = new HashMap<>();
        String[] pairs = formData.split("&");
        for (String pair : pairs) {
            String[] parts = pair.split("=", 2);
            try {
                String key = URLDecoder.decode(parts[0], "UTF-8");
                String value = parts.length > 1 ? URLDecoder.decode(parts[1], "UTF-8") : "";
                map.put(key, value);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
        return map;
    }
}

// View registered students
class ViewHandler implements HttpHandler {
    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!HostelServer.isAuthenticated(exchange)) {
            exchange.getResponseHeaders().set("Location", "/");
            exchange.sendResponseHeaders(302, -1);
            return;
        }

        File file = new File("data/students.txt");
        if (!file.exists()) file.createNewFile();

        StringBuilder response = new StringBuilder();
        response.append("<html><head><title>Student List</title><link rel='stylesheet' href='/style.css'></head><body>");
        response.append("<div class='container'><h2>Registered Students</h2>");
        response.append("<button onclick='window.print()'>🖨️ Print</button><table><tr><th>Details</th></tr>");

        BufferedReader br = new BufferedReader(new FileReader(file));
        String line;
        while ((line = br.readLine()) != null) {
            response.append("<tr><td>").append(line).append("</td></tr>");
        }
        br.close();

        response.append("</table><br><a href='/index.html'>← Back to Form</a> | <a href='/logout'>Logout</a></div></body></html>");

        byte[] bytes = response.toString().getBytes();
        exchange.sendResponseHeaders(200, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}

// Logout
class LogoutHandler implements HttpHandler {
    @Override
    public void handle(HttpExchange exchange) throws IOException {
        HostelServer.logout(exchange);
        String html = "<html><body><div class='container'><h2>You have been logged out.</h2><a href='/'>← Login Again</a></div></body></html>";
        byte[] bytes = html.getBytes();
        exchange.sendResponseHeaders(200, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
