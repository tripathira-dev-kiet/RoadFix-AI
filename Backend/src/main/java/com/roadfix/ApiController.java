package com.roadfix;

import org.bson.Document;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDate;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "*")
public class ApiController {

    private final MongoTemplate mongoTemplate;

    // Connection cache to keep UI responsive
    private volatile Boolean cachedMongoStatus = null;
    private volatile long lastMongoCheck = 0;
    private static final long MONGO_CHECK_INTERVAL_MS = 5000;

    @Autowired(required = false)
    public ApiController(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        // Run database initialization in background thread so Spring Boot starts instantly
        new Thread(this::initDatabase, "mongo-init-thread").start();
    }

    public boolean isMongoConnected() {
        if (mongoTemplate == null) return false;
        long now = System.currentTimeMillis();
        if (cachedMongoStatus != null && (now - lastMongoCheck < MONGO_CHECK_INTERVAL_MS)) {
            return cachedMongoStatus;
        }
        boolean connected = checkMongoDirect();
        cachedMongoStatus = connected;
        lastMongoCheck = now;
        return connected;
    }

    private void invalidateMongoCache() {
        cachedMongoStatus = null;
        lastMongoCheck = 0;
    }

    private String getMongoUri() {
        String envUri = System.getenv("MONGODB_URI");
        if (envUri != null && !envUri.isBlank()) return envUri.trim();
        String propUri = System.getProperty("MONGODB_URI");
        if (propUri != null && !propUri.isBlank()) return propUri.trim();
        return "mongodb://localhost:27017/roadfix_db";
    }

    private boolean checkMongoDirect() {
        try {
            String uri = getMongoUri();
            if (uri.contains("<") && uri.contains(">")) {
                System.err.println(">>> [MONGODB AUTH ERROR] Connection string contains '<>' placeholder. Password must be filled in .env.");
                return false;
            }
            // If local URI, perform a non-blocking quick socket probe (400ms) before ping
            if (uri.contains("localhost") || uri.contains("127.0.0.1")) {
                try (Socket socket = new Socket()) {
                    socket.connect(new InetSocketAddress("127.0.0.1", 27017), 400);
                } catch (Exception socketEx) {
                    return false;
                }
            }
            Document ping = mongoTemplate.executeCommand(new Document("ping", 1));
            return ping != null;
        } catch (Exception e) {
            System.err.println(">>> [MONGODB CONNECTION ERROR] " + e.getMessage());
            return false;
        }
    }

    private ResponseEntity<Map<String, Object>> mongoUnavailableResponse() {
        String uri = getMongoUri();
        Map<String, Object> err = new HashMap<>();
        err.put("success", false);
        err.put("databaseConnected", false);
        if (uri.contains("mongodb+srv://")) {
            err.put("message", "MongoDB Atlas is not reachable. Check your .env MONGODB_URI credentials and Atlas Network Access IP whitelist (0.0.0.0/0).");
        } else {
            err.put("message", "Local MongoDB server is not running. Start mongod on port 27017 or configure MONGODB_URI in .env.");
        }
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(err);
    }

    private void initDatabase() {
        if (isMongoConnected()) {
            try {
                System.out.println(">>> [MONGODB CONNECTED] Connected to database: " + mongoTemplate.getDb().getName());

                // Seed ONLY 1 starter Admin account if no ADMIN exists in 'users' collection
                long adminCount = mongoTemplate.count(new Query(Criteria.where("role").is("ADMIN")), "users");
                if (adminCount == 0) {
                    String today = LocalDate.now().toString();
                    User adminUser = new User("USR-101", "Municipal Administrator", "admin@roadfix.ai", "9811002233", "ADMIN", "Administration", "admin123", today);
                    mongoTemplate.save(adminUser, "users");
                    System.out.println(">>> [MONGODB INIT] Seeded 1 starter Admin account into 'users' collection.");
                }

                // Seed default carousel slides ONLY if 'slides' collection is empty
                long slideCount = mongoTemplate.count(new Query(), "slides");
                if (slideCount == 0) {
                    for (Map<String, Object> slide : getDefaultSlidesList()) {
                        mongoTemplate.save(new Document(slide), "slides");
                    }
                    System.out.println(">>> [MONGODB INIT] Seeded default carousel slides into 'slides' collection.");
                }

                System.out.println(">>> [MONGODB READY] 'users'=" + mongoTemplate.count(new Query(), "users")
                        + " | 'issues'=" + mongoTemplate.count(new Query(), "issues")
                        + " | 'feedbacks'=" + mongoTemplate.count(new Query(), "feedbacks"));

            } catch (Exception e) {
                System.err.println("MongoDB init error: " + e.getMessage());
            }
        } else {
            System.err.println(">>> [MONGODB DISCONNECTED] Could not connect to MongoDB on startup. Check .env MONGODB_URI & network access.");
        }
    }

    private User sanitizeUser(User u) {
        if (u == null) return null;
        return new User(
            u.getId(),
            u.getFullName(),
            u.getEmail(),
            u.getPhone(),
            u.getRole(),
            u.getDepartmentName(),
            "***",
            u.getCreatedAt()
        );
    }

    private String generateNextUserId() {
        List<User> users = mongoTemplate.findAll(User.class, "users");
        int maxNum = 100;
        Pattern p = Pattern.compile("^USR-(\\d+)$", Pattern.CASE_INSENSITIVE);
        for (User u : users) {
            if (u.getId() != null) {
                Matcher m = p.matcher(u.getId().trim());
                if (m.matches()) {
                    try {
                        int val = Integer.parseInt(m.group(1));
                        if (val > maxNum) maxNum = val;
                    } catch (NumberFormatException ignored) {}
                }
            }
        }
        int next = maxNum + 1;
        while (mongoTemplate.exists(new Query(Criteria.where("id").is("USR-" + next)), User.class, "users")) {
            next++;
        }
        return "USR-" + next;
    }

    private String generateNextComplaintId() {
        List<Complaint> issues = mongoTemplate.findAll(Complaint.class, "issues");
        int maxNum = 100;
        Pattern p = Pattern.compile("^RF-(\\d+)$", Pattern.CASE_INSENSITIVE);
        for (Complaint c : issues) {
            if (c.getId() != null) {
                Matcher m = p.matcher(c.getId().trim());
                if (m.matches()) {
                    try {
                        int val = Integer.parseInt(m.group(1));
                        if (val > maxNum) maxNum = val;
                    } catch (NumberFormatException ignored) {}
                }
            }
        }
        int next = maxNum + 1;
        while (mongoTemplate.exists(new Query(Criteria.where("id").is("RF-" + next)), Complaint.class, "issues")) {
            next++;
        }
        return "RF-" + next;
    }

    // =========================================================================
    // 1. USER AUTHENTICATION, VALIDATION & ADMIN STAFF MANAGEMENT
    // =========================================================================

    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final Pattern PHONE_10_DIGIT_PATTERN = Pattern.compile("^\\d{10}$");
    private static final String STAFF_PW_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz23456789";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private ResponseEntity<Map<String, Object>> errorResponse(HttpStatus status, String message) {
        Map<String, Object> err = new HashMap<>();
        err.put("success", false);
        err.put("message", message);
        return ResponseEntity.status(status).body(err);
    }

    private boolean isValidEmail(String email) {
        return email != null && email.contains("@") && EMAIL_PATTERN.matcher(email).matches();
    }

    private String generateStaffPassword() {
        StringBuilder sb = new StringBuilder("RF");
        for (int i = 0; i < 6; i++) {
            sb.append(STAFF_PW_CHARS.charAt(SECURE_RANDOM.nextInt(STAFF_PW_CHARS.length())));
        }
        return sb.toString();
    }

    @PostMapping("/auth/register")
    public ResponseEntity<?> registerUser(@RequestBody Map<String, Object> body) {
        String email = body.get("email") != null ? body.get("email").toString().trim().toLowerCase() : "";
        String fullName = body.get("fullName") != null ? body.get("fullName").toString().trim() : "";
        String phone = body.get("phone") != null ? body.get("phone").toString().replaceAll("\\s+", "") : "";
        String requestedRole = body.get("role") != null ? body.get("role").toString().trim().toUpperCase() : "CITIZEN";
        if ("DEPARTMENT_OFFICER".equalsIgnoreCase(requestedRole)) requestedRole = "STAFF";
        String password = body.get("password") != null ? body.get("password").toString().trim() : "";

        // Public registration is strictly for Citizens only; Field Staff must be added by Admin
        if (!"CITIZEN".equals(requestedRole)) {
            return errorResponse(HttpStatus.FORBIDDEN,
                "Self-registration is only allowed for Citizens. Field Staff accounts must be added by the Municipal Admin.");
        }

        if (fullName.length() < 2) {
            return errorResponse(HttpStatus.BAD_REQUEST, "Full Name is required (minimum 2 characters).");
        }
        if (!isValidEmail(email)) {
            return errorResponse(HttpStatus.BAD_REQUEST, "Please enter a valid email address containing '@' (e.g. name@example.com).");
        }
        if (!PHONE_10_DIGIT_PATTERN.matcher(phone).matches()) {
            return errorResponse(HttpStatus.BAD_REQUEST, "Mobile number must be exactly 10 digits.");
        }
        if (password.length() < 6) {
            return errorResponse(HttpStatus.BAD_REQUEST, "Password must be at least 6 characters long.");
        }

        if (!isMongoConnected()) {
            return mongoUnavailableResponse();
        }

        try {
            Query query = new Query(Criteria.where("email").regex("^" + Pattern.quote(email) + "$", "i"));
            User existing = mongoTemplate.findOne(query, User.class, "users");

            if (existing != null) {
                return errorResponse(HttpStatus.CONFLICT,
                    "User with email '" + email + "' is already registered in MongoDB database. Please log in.");
            }

            String userId = generateNextUserId();
            User newUser = new User(
                userId,
                fullName,
                email,
                phone,
                "CITIZEN",
                null,
                password,
                LocalDate.now().toString()
            );

            mongoTemplate.insert(newUser, "users");
            System.out.println(">>> [MONGODB REGISTER SUCCESS] Collection 'users' | Email: " + email + " | Role: CITIZEN | ID: " + userId);

            Map<String, Object> res = new HashMap<>();
            res.put("success", true);
            res.put("database", "MongoDB");
            res.put("collection", "users");
            res.put("message", "Citizen account registered successfully in MongoDB!");
            res.put("user", sanitizeUser(newUser));
            return ResponseEntity.ok(res);

        } catch (Exception e) {
            invalidateMongoCache();
            System.err.println("MongoDB register error: " + e.getMessage());
            return errorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "MongoDB save error: " + e.getMessage());
        }
    }

    @PostMapping("/admin/staff")
    public ResponseEntity<?> adminAddStaff(@RequestBody Map<String, Object> body) {
        if (!isMongoConnected()) {
            return mongoUnavailableResponse();
        }

        String adminEmail = body.get("adminEmail") != null ? body.get("adminEmail").toString().trim().toLowerCase() : "";
        if (adminEmail.isEmpty()) {
            return errorResponse(HttpStatus.FORBIDDEN, "Admin authentication required to add Field Staff.");
        }
        User adminUser = mongoTemplate.findOne(
            new Query(Criteria.where("email").regex("^" + Pattern.quote(adminEmail) + "$", "i")),
            User.class,
            "users"
        );
        if (adminUser == null || !"ADMIN".equalsIgnoreCase(adminUser.getRole())) {
            return errorResponse(HttpStatus.FORBIDDEN, "Only a verified Municipal Admin can add Field Staff.");
        }

        String fullName = body.get("fullName") != null ? body.get("fullName").toString().trim() : "";
        String email = body.get("email") != null ? body.get("email").toString().trim().toLowerCase() : "";
        String phone = body.get("phone") != null ? body.get("phone").toString().replaceAll("\\s+", "") : "";
        String departmentName = body.get("departmentName") != null ? body.get("departmentName").toString().trim() : "";
        String password = body.get("password") != null ? body.get("password").toString().trim() : "";

        if (fullName.length() < 2) {
            return errorResponse(HttpStatus.BAD_REQUEST, "Staff Full Name is required (minimum 2 characters).");
        }
        if (!isValidEmail(email)) {
            return errorResponse(HttpStatus.BAD_REQUEST, "Please enter a valid staff email containing '@' (e.g. staff@roadfix.ai).");
        }
        if (!PHONE_10_DIGIT_PATTERN.matcher(phone).matches()) {
            return errorResponse(HttpStatus.BAD_REQUEST, "Staff mobile number must be exactly 10 digits.");
        }
        if (departmentName.isEmpty()) {
            return errorResponse(HttpStatus.BAD_REQUEST, "Municipal Department is required for Field Staff.");
        }

        if (password.isEmpty()) {
            password = generateStaffPassword();
        } else if (password.length() < 6) {
            return errorResponse(HttpStatus.BAD_REQUEST, "Staff password must be at least 6 characters long.");
        }

        try {
            Query query = new Query(Criteria.where("email").regex("^" + Pattern.quote(email) + "$", "i"));
            User existing = mongoTemplate.findOne(query, User.class, "users");
            if (existing != null) {
                return errorResponse(HttpStatus.CONFLICT, "A user with email '" + email + "' already exists in MongoDB.");
            }

            String userId = generateNextUserId();
            User newStaff = new User(
                userId,
                fullName,
                email,
                phone,
                "STAFF",
                departmentName,
                password,
                LocalDate.now().toString()
            );

            mongoTemplate.insert(newStaff, "users");
            System.out.println(">>> [ADMIN ADDED STAFF] Collection 'users' | Email: " + email + " | Dept: " + departmentName + " | ID: " + userId);

            Map<String, Object> credentials = new LinkedHashMap<>();
            credentials.put("id", userId);
            credentials.put("fullName", fullName);
            credentials.put("email", email);
            credentials.put("password", password);
            credentials.put("departmentName", departmentName);
            credentials.put("role", "STAFF");

            Map<String, Object> res = new HashMap<>();
            res.put("success", true);
            res.put("message", "Field Staff '" + fullName + "' added to MongoDB! Share the email and password below for login.");
            res.put("user", sanitizeUser(newStaff));
            res.put("credentials", credentials);
            return ResponseEntity.ok(res);
        } catch (Exception e) {
            invalidateMongoCache();
            return errorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to add Field Staff: " + e.getMessage());
        }
    }

    @PostMapping("/auth/login")
    public ResponseEntity<?> login(@RequestBody Map<String, Object> body) {
        String email = body.get("email") != null ? body.get("email").toString().trim().toLowerCase() : "";
        String password = body.get("password") != null ? body.get("password").toString().trim() : "";
        String selectedRole = body.get("role") != null ? body.get("role").toString().trim().toUpperCase() : "";
        if ("DEPARTMENT_OFFICER".equalsIgnoreCase(selectedRole)) selectedRole = "STAFF";

        if (!isValidEmail(email)) {
            return errorResponse(HttpStatus.BAD_REQUEST, "Please enter a valid email address containing '@' (e.g. name@example.com).");
        }
        if (password.isEmpty()) {
            return errorResponse(HttpStatus.BAD_REQUEST, "Password is required.");
        }

        if (!isMongoConnected()) {
            return mongoUnavailableResponse();
        }

        try {
            Query query = new Query(Criteria.where("email").regex("^" + Pattern.quote(email) + "$", "i"));
            User user = mongoTemplate.findOne(query, User.class, "users");

            if (user == null) {
                return errorResponse(HttpStatus.NOT_FOUND, "Account not found for email '" + email + "'.");
            }

            String actualRole = user.getRole() != null ? user.getRole().trim().toUpperCase() : "CITIZEN";
            if ("DEPARTMENT_OFFICER".equalsIgnoreCase(actualRole)) actualRole = "STAFF";

            if (!selectedRole.isEmpty() && !actualRole.equals(selectedRole)) {
                return errorResponse(HttpStatus.FORBIDDEN,
                    "This email is registered as " + actualRole + ", not " + selectedRole + ". Please select '" + actualRole + "' in Login As.");
            }

            if (!password.equals(user.getPassword())) {
                return errorResponse(HttpStatus.UNAUTHORIZED, "Incorrect password. Please try again.");
            }

            User safeUser = sanitizeUser(user);
            Map<String, Object> res = new HashMap<>();
            res.put("success", true);
            res.put("message", "Login successful via MongoDB database!");
            res.put("user", safeUser);
            res.put("email", safeUser.getEmail());
            res.put("role", safeUser.getRole());
            res.put("fullName", safeUser.getFullName());
            return ResponseEntity.ok(res);

        } catch (Exception e) {
            invalidateMongoCache();
            System.err.println("MongoDB login query error: " + e.getMessage());
            return errorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Database error during login: " + e.getMessage());
        }
    }

    @GetMapping("/auth/users")
    public ResponseEntity<?> getAllUsers() {
        if (!isMongoConnected()) {
            return mongoUnavailableResponse();
        }
        try {
            List<User> list = mongoTemplate.findAll(User.class, "users");
            List<User> safeList = new ArrayList<>();
            for (User u : list) {
                safeList.add(sanitizeUser(u));
            }
            return ResponseEntity.ok(safeList);
        } catch (Exception e) {
            invalidateMongoCache();
            System.err.println("MongoDB get users error: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Collections.emptyList());
        }
    }

    @DeleteMapping("/auth/users/{id}")
    public ResponseEntity<?> deleteUser(@PathVariable String id) {
        if (!isMongoConnected()) {
            return mongoUnavailableResponse();
        }
        try {
            Query query = new Query(Criteria.where("id").regex("^" + Pattern.quote(id.trim()) + "$", "i"));
            User existing = mongoTemplate.findOne(query, User.class, "users");
            if (existing == null) {
                return ResponseEntity.notFound().build();
            }
            if ("ADMIN".equalsIgnoreCase(existing.getRole())) {
                return errorResponse(HttpStatus.FORBIDDEN, "Primary Admin account cannot be deleted.");
            }
            mongoTemplate.remove(new Query(Criteria.where("id").is(existing.getId())), User.class, "users");
            Map<String, Object> res = new HashMap<>();
            res.put("success", true);
            res.put("deletedId", existing.getId());
            return ResponseEntity.ok(res);
        } catch (Exception e) {
            invalidateMongoCache();
            return errorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to delete user: " + e.getMessage());
        }
    }

    // =========================================================================
    // 2. COMPLAINTS / ISSUES (MongoDB: issues & work_proofs collections)
    // =========================================================================

    @GetMapping("/complaints")
    public ResponseEntity<?> getComplaints(@RequestParam(required = false) String email) {
        if (!isMongoConnected()) {
            return mongoUnavailableResponse();
        }
        try {
            Query query = new Query().with(Sort.by(Sort.Direction.DESC, "date", "_id"));
            if (email != null && !email.isBlank()) {
                query.addCriteria(Criteria.where("citizenEmail").regex("^" + Pattern.quote(email.trim()) + "$", "i"));
            }
            List<Complaint> list = mongoTemplate.find(query, Complaint.class, "issues");
            return ResponseEntity.ok(list);
        } catch (Exception e) {
            invalidateMongoCache();
            System.err.println("MongoDB get complaints error: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Collections.emptyList());
        }
    }

    private static final double MAX_GEOTAG_DISTANCE_METERS = 500.0;
    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(6))
        .build();
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final Set<String> LOCATION_STOP_WORDS = new HashSet<>(Arrays.asList(
        "near", "road", "street", "marg", "lane", "path", "sector", "block", "plot", "house",
        "building", "gate", "main", "cross", "chowk", "chauraha", "nagar", "colony", "area",
        "india", "district", "tehsil", "taluk", "division", "the", "and", "for", "from", "with",
        "opposite", "opp", "behind", "beside", "front", "outside", "inside", "next", "towards",
        "post", "office", "urban", "rural", "municipal", "corporation", "pin", "code", "zone"
    ));

    private double haversineMeters(double lat1, double lon1, double lat2, double lon2) {
        final double R = 6371000.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
            + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
            * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return R * c;
    }

    private Set<String> extractLocationTokens(String text) {
        Set<String> tokens = new HashSet<>();
        if (text == null) return tokens;
        String cleaned = text.toLowerCase().replaceAll("[^a-z0-9\\s]", " ");
        for (String part : cleaned.split("\\s+")) {
            if (part.length() >= 3 && !LOCATION_STOP_WORDS.contains(part)) {
                tokens.add(part);
            }
        }
        return tokens;
    }

    private boolean locationTextMatchesGeotag(String enteredLocation, String geotagAddress) {
        if (enteredLocation == null || enteredLocation.isBlank()) return false;
        String lower = enteredLocation.trim().toLowerCase();
        if (lower.startsWith("coordinates:")) return false;
        if (geotagAddress == null || geotagAddress.isBlank()) return true;

        String geoLower = geotagAddress.trim().toLowerCase();
        if (geoLower.contains(lower) || lower.contains(geoLower)) return true;

        Set<String> enteredTokens = extractLocationTokens(lower);
        Set<String> geoTokens = extractLocationTokens(geoLower);
        if (enteredTokens.isEmpty() || geoTokens.isEmpty()) return true;

        for (String t : enteredTokens) {
            if (geoTokens.contains(t)) return true;
            for (String g : geoTokens) {
                if (t.length() >= 4 && g.length() >= 4 && (g.startsWith(t) || t.startsWith(g))) {
                    return true;
                }
            }
        }
        return false;
    }

    @GetMapping("/geocode/reverse")
    public ResponseEntity<?> reverseGeocode(@RequestParam double lat, @RequestParam double lon) {
        if (lat < -90 || lat > 90 || lon < -180 || lon > 180) {
            return errorResponse(HttpStatus.BAD_REQUEST, "Invalid GPS coordinates.");
        }

        // Primary: OpenStreetMap Nominatim (detailed street/landmark address)
        try {
            String url = String.format(Locale.US,
                "https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=%.7f&lon=%.7f&zoom=18&addressdetails=1",
                lat, lon);
            HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(8))
                .header("User-Agent", "RoadFixAI-CivicPortal/1.0 (municipal-hazard-tracker)")
                .header("Accept", "application/json")
                .GET()
                .build();

            HttpResponse<String> resp = HTTP_CLIENT.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() == 200 && resp.body() != null && !resp.body().isBlank()) {
                JsonNode root = OBJECT_MAPPER.readTree(resp.body());
                String displayName = root.path("display_name").asText("").trim();
                JsonNode addr = root.path("address");

                List<String> parts = new ArrayList<>();
                String[] keys = {"amenity", "building", "road", "neighbourhood", "suburb", "village", "town", "city_district", "city", "county", "state", "postcode"};
                for (String k : keys) {
                    String val = addr.path(k).asText("").trim();
                    if (!val.isEmpty() && !parts.contains(val)) {
                        parts.add(val);
                    }
                }
                String readable = !parts.isEmpty() ? String.join(", ", parts) : displayName;
                if (!readable.isEmpty()) {
                    Map<String, Object> result = new LinkedHashMap<>();
                    result.put("success", true);
                    result.put("address", readable);
                    result.put("fullAddress", displayName.isEmpty() ? readable : displayName);
                    result.put("latitude", lat);
                    result.put("longitude", lon);
                    result.put("source", "openstreetmap");
                    return ResponseEntity.ok(result);
                }
            }
        } catch (Exception e) {
            System.err.println(">>> [GEOCODE NOMINATIM NOTE] " + e.getMessage());
        }

        // Fallback: BigDataCloud client reverse geocoder
        try {
            String url = String.format(Locale.US,
                "https://api.bigdatacloud.net/data/reverse-geocode-client?latitude=%.7f&longitude=%.7f&localityLanguage=en",
                lat, lon);
            HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(8))
                .header("Accept", "application/json")
                .GET()
                .build();

            HttpResponse<String> resp = HTTP_CLIENT.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() == 200 && resp.body() != null && !resp.body().isBlank()) {
                JsonNode root = OBJECT_MAPPER.readTree(resp.body());
                List<String> parts = new ArrayList<>();
                String[] keys = {"locality", "city", "principalSubdivision", "postcode", "countryName"};
                for (String k : keys) {
                    String val = root.path(k).asText("").trim();
                    if (!val.isEmpty() && !parts.contains(val)) {
                        parts.add(val);
                    }
                }
                if (!parts.isEmpty()) {
                    String readable = String.join(", ", parts);
                    Map<String, Object> result = new LinkedHashMap<>();
                    result.put("success", true);
                    result.put("address", readable);
                    result.put("fullAddress", readable);
                    result.put("latitude", lat);
                    result.put("longitude", lon);
                    result.put("source", "bigdatacloud");
                    return ResponseEntity.ok(result);
                }
            }
        } catch (Exception e) {
            System.err.println(">>> [GEOCODE FALLBACK NOTE] " + e.getMessage());
        }

        return errorResponse(HttpStatus.BAD_GATEWAY, "Unable to fetch exact street address right now. Please try again.");
    }

    @PostMapping("/complaints")
    public ResponseEntity<?> createComplaint(@RequestBody Complaint complaint) {
        if (!isMongoConnected()) {
            return mongoUnavailableResponse();
        }
        try {
            if (complaint.getLocation() == null || complaint.getLocation().trim().isEmpty()) {
                return errorResponse(HttpStatus.BAD_REQUEST, "Please fill correct location details.");
            }
            if (complaint.getLocation().trim().toLowerCase().startsWith("coordinates:")) {
                return errorResponse(HttpStatus.BAD_REQUEST, "Please fetch exact location address using GPS instead of raw coordinates.");
            }
            if (complaint.getDescription() == null || complaint.getDescription().trim().isEmpty()) {
                return errorResponse(HttpStatus.BAD_REQUEST, "Detailed description is required.");
            }
            if (complaint.getCitizenEmail() != null && !complaint.getCitizenEmail().isBlank()) {
                String cleanEmail = complaint.getCitizenEmail().trim().toLowerCase();
                if (!isValidEmail(cleanEmail)) {
                    return errorResponse(HttpStatus.BAD_REQUEST, "Please provide a valid email address containing '@'.");
                }
                complaint.setCitizenEmail(cleanEmail);
            }

            // Strict Geotag & GPS Verification
            if (complaint.getLatitude() == null || complaint.getLongitude() == null
                    || complaint.getPhotoLatitude() == null || complaint.getPhotoLongitude() == null) {
                return errorResponse(HttpStatus.BAD_REQUEST,
                    "GPS location and live camera geotag are required. Please enable location, capture a geotagged live photo, and try again.");
            }

            double distanceMeters = haversineMeters(
                complaint.getLatitude(), complaint.getLongitude(),
                complaint.getPhotoLatitude(), complaint.getPhotoLongitude()
            );
            if (distanceMeters > MAX_GEOTAG_DISTANCE_METERS) {
                return errorResponse(HttpStatus.BAD_REQUEST,
                    "Geotag location and GPS location do not match (" + Math.round(distanceMeters) + "m apart). Please fill correct details / correct location and retake the live photo at the spot.");
            }

            if (complaint.getPhotoAddress() != null && !complaint.getPhotoAddress().isBlank()) {
                if (!locationTextMatchesGeotag(complaint.getLocation(), complaint.getPhotoAddress())) {
                    return errorResponse(HttpStatus.BAD_REQUEST,
                        "Entered location does not match your live geotag location. Please fill correct location details.");
                }
            }

            complaint.setGeotagVerified(true);
            complaint.setGeotagDistanceMeters(Math.round(distanceMeters * 10.0) / 10.0);
            if (complaint.getId() == null || complaint.getId().isBlank()) {
                complaint.setId(generateNextComplaintId());
            } else {
                complaint.setId(complaint.getId().trim().toUpperCase());
            }
            if (complaint.getStatus() == null || complaint.getStatus().isBlank()) {
                complaint.setStatus("SUBMITTED");
            }
            if (complaint.getDate() == null || complaint.getDate().isBlank()) {
                complaint.setDate(LocalDate.now().toString());
            }
            if (complaint.getDepartment() == null || complaint.getDepartment().isBlank()) {
                complaint.setDepartment("Pending Assignment");
            }
            if (complaint.getPhotoUrl() == null || complaint.getPhotoUrl().isBlank()) {
                complaint.setPhotoUrl("https://images.unsplash.com/photo-1515162816999-a0c47dc192f7?auto=format&fit=crop&w=1200&q=80");
            }

            Query query = new Query(Criteria.where("id").regex("^" + Pattern.quote(complaint.getId()) + "$", "i"));
            Complaint existing = mongoTemplate.findOne(query, Complaint.class, "issues");

            if (existing != null) {
                complaint.setId(existing.getId());
                mongoTemplate.save(complaint, "issues");
                System.out.println(">>> [MONGODB ISSUE UPDATED] Collection 'issues' | ID: " + complaint.getId());
            } else {
                mongoTemplate.insert(complaint, "issues");
                System.out.println(">>> [MONGODB ISSUE INSERTED] Collection 'issues' | Tracking ID: " + complaint.getId() + " | Title: " + complaint.getTitle());
            }
            return ResponseEntity.ok(complaint);
        } catch (Exception e) {
            invalidateMongoCache();
            System.err.println("MongoDB createComplaint error: " + e.getMessage());
            Map<String, Object> err = new HashMap<>();
            err.put("success", false);
            err.put("message", "Failed to save complaint to MongoDB: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(err);
        }
    }

    @GetMapping("/complaints/{id}")
    public ResponseEntity<?> getComplaintById(@PathVariable String id) {
        if (!isMongoConnected()) {
            return mongoUnavailableResponse();
        }
        try {
            Query query = new Query(Criteria.where("id").regex("^" + Pattern.quote(id.trim()) + "$", "i"));
            Complaint c = mongoTemplate.findOne(query, Complaint.class, "issues");
            if (c != null) {
                return ResponseEntity.ok(c);
            }
            return ResponseEntity.notFound().build();
        } catch (Exception e) {
            invalidateMongoCache();
            System.err.println("MongoDB getComplaintById error: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    private String strVal(Map<String, Object> map, String key, String fallback) {
        Object val = map.get(key);
        return val != null ? val.toString() : fallback;
    }

    @PutMapping("/complaints/{id}")
    public ResponseEntity<?> updateComplaint(@PathVariable String id, @RequestBody Map<String, Object> updates) {
        if (!isMongoConnected()) {
            return mongoUnavailableResponse();
        }
        try {
            Query query = new Query(Criteria.where("id").regex("^" + Pattern.quote(id.trim()) + "$", "i"));
            Complaint existing = mongoTemplate.findOne(query, Complaint.class, "issues");
            if (existing == null) {
                return ResponseEntity.notFound().build();
            }

            Update update = new Update();
            if (updates.containsKey("status") && updates.get("status") != null) {
                String newStatus = strVal(updates, "status", "");
                update.set("status", newStatus);
                if ("RESOLVED".equalsIgnoreCase(newStatus)) {
                    update.set("resolvedAt", LocalDate.now().toString());
                }
            }
            if (updates.containsKey("department") && updates.get("department") != null) {
                update.set("department", strVal(updates, "department", ""));
            }
            if (updates.containsKey("assignedOfficer") || updates.containsKey("officerName")) {
                String officer = updates.get("assignedOfficer") != null
                    ? updates.get("assignedOfficer").toString()
                    : strVal(updates, "officerName", "");
                update.set("assignedOfficer", officer);
            }
            if (updates.containsKey("repairPhotoUrl") && updates.get("repairPhotoUrl") != null) {
                update.set("repairPhotoUrl", strVal(updates, "repairPhotoUrl", ""));
            }
            if (updates.containsKey("repairNotes") && updates.get("repairNotes") != null) {
                update.set("repairNotes", strVal(updates, "repairNotes", ""));
            }
            if (updates.containsKey("materialsUsed") && updates.get("materialsUsed") != null) {
                update.set("materialsUsed", strVal(updates, "materialsUsed", ""));
            }

            mongoTemplate.updateFirst(new Query(Criteria.where("id").is(existing.getId())), update, Complaint.class, "issues");

            // Upsert work_proofs record when repair proof/notes are provided
            if (updates.containsKey("repairPhotoUrl") || updates.containsKey("repairNotes") || updates.containsKey("materialsUsed")) {
                Query proofQuery = new Query(Criteria.where("trackingNumber").is(existing.getId()));
                String defaultOfficer = existing.getAssignedOfficer() != null ? existing.getAssignedOfficer() : "Field Operations Officer";
                String officerName = updates.get("officerName") != null
                    ? updates.get("officerName").toString()
                    : (updates.get("assignedOfficer") != null ? updates.get("assignedOfficer").toString() : defaultOfficer);
                String deptName = updates.get("department") != null
                    ? updates.get("department").toString()
                    : (existing.getDepartment() != null ? existing.getDepartment() : "Roads & Infrastructure");

                Update proofUpdate = new Update()
                    .set("trackingNumber", existing.getId())
                    .set("officerName", officerName)
                    .set("departmentName", deptName)
                    .set("resolvedAt", LocalDate.now().toString());

                if (updates.containsKey("repairPhotoUrl") && updates.get("repairPhotoUrl") != null) {
                    proofUpdate.set("afterPhotoUrl", strVal(updates, "repairPhotoUrl", ""));
                }
                if (updates.containsKey("repairNotes") && updates.get("repairNotes") != null) {
                    proofUpdate.set("completionNotes", strVal(updates, "repairNotes", ""));
                }
                if (updates.containsKey("materialsUsed") && updates.get("materialsUsed") != null) {
                    proofUpdate.set("materialsUsed", strVal(updates, "materialsUsed", ""));
                }
                mongoTemplate.upsert(proofQuery, proofUpdate, "work_proofs");
                System.out.println(">>> [MONGODB WORK PROOF] Upserted work proof for issue: " + existing.getId());
            }

            Complaint updated = mongoTemplate.findOne(new Query(Criteria.where("id").is(existing.getId())), Complaint.class, "issues");
            return ResponseEntity.ok(updated);
        } catch (Exception e) {
            invalidateMongoCache();
            System.err.println("MongoDB updateComplaint error: " + e.getMessage());
            return errorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to update complaint: " + e.getMessage());
        }
    }

    @DeleteMapping("/complaints/{id}")
    public ResponseEntity<?> deleteComplaint(@PathVariable String id) {
        if (!isMongoConnected()) {
            return mongoUnavailableResponse();
        }
        try {
            Query query = new Query(Criteria.where("id").regex("^" + Pattern.quote(id.trim()) + "$", "i"));
            Complaint existing = mongoTemplate.findOne(query, Complaint.class, "issues");
            if (existing == null) {
                return ResponseEntity.notFound().build();
            }
            mongoTemplate.remove(new Query(Criteria.where("id").is(existing.getId())), Complaint.class, "issues");
            mongoTemplate.remove(new Query(Criteria.where("trackingNumber").is(existing.getId())), "work_proofs");
            Map<String, Object> res = new HashMap<>();
            res.put("success", true);
            res.put("deletedId", existing.getId());
            return ResponseEntity.ok(res);
        } catch (Exception e) {
            invalidateMongoCache();
            Map<String, Object> err = new HashMap<>();
            err.put("success", false);
            err.put("message", "Failed to delete complaint: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(err);
        }
    }

    // =========================================================================
    // 3. CITIZEN FEEDBACKS (MongoDB: feedbacks collection)
    // =========================================================================

    @PostMapping("/feedback")
    public ResponseEntity<?> submitFeedback(@RequestBody Map<String, Object> body) {
        if (!isMongoConnected()) {
            return mongoUnavailableResponse();
        }

        String tracking = body.get("complaintId") != null ? body.get("complaintId").toString().trim().toUpperCase() : "";
        String cName = body.get("citizenName") != null ? body.get("citizenName").toString().trim() : "Citizen";
        String cEmail = body.get("citizenEmail") != null ? body.get("citizenEmail").toString().trim().toLowerCase() : "";
        int rating = 5;
        if (body.get("rating") != null) {
            try {
                rating = Math.max(1, Math.min(5, Integer.parseInt(body.get("rating").toString())));
            } catch (Exception ignored) {}
        }
        String comment = body.get("comments") != null ? body.get("comments").toString().trim() :
                        (body.get("comment") != null ? body.get("comment").toString().trim() : "");

        if (tracking.isEmpty() || comment.isEmpty()) {
            return errorResponse(HttpStatus.BAD_REQUEST, "Complaint ID and feedback comments are required.");
        }
        if (!cEmail.isEmpty() && !isValidEmail(cEmail)) {
            return errorResponse(HttpStatus.BAD_REQUEST, "Please provide a valid email address containing '@'.");
        }

        String resolutionSpeed = body.get("resolutionSpeed") != null ? body.get("resolutionSpeed").toString() : (rating >= 5 ? "Rapid & Efficient" : "Quick");
        String experience = body.get("experience") != null ? body.get("experience").toString() : "Good";
        String today = LocalDate.now().toString();

        try {
            // Update existing review for this complaintId instead of creating duplicate feedback
            Query existingQuery = new Query(Criteria.where("complaintId").regex("^" + Pattern.quote(tracking) + "$", "i"));
            Document existing = mongoTemplate.findOne(existingQuery, Document.class, "feedbacks");

            if (existing != null) {
                Update update = new Update()
                    .set("trackingNumber", tracking)
                    .set("complaintId", tracking)
                    .set("citizenName", cName)
                    .set("citizenEmail", cEmail)
                    .set("rating", rating)
                    .set("resolutionSpeed", resolutionSpeed)
                    .set("experience", experience)
                    .set("comments", comment)
                    .set("date", today);
                mongoTemplate.updateFirst(new Query(Criteria.where("_id").is(existing.get("_id"))), update, "feedbacks");
                System.out.println(">>> [MONGODB FEEDBACK UPDATED] Collection 'feedbacks' | Tracking: " + tracking + " | Rating: " + rating);

                Map<String, Object> res = new HashMap<>();
                res.put("success", true);
                res.put("updated", true);
                res.put("id", existing.get("_id") != null ? existing.get("_id").toString() : "");
                res.put("message", "Your review has been updated successfully!");
                return ResponseEntity.ok(res);
            }

            Document doc = new Document();
            doc.put("trackingNumber", tracking);
            doc.put("complaintId", tracking);
            doc.put("citizenName", cName);
            doc.put("citizenEmail", cEmail);
            doc.put("rating", rating);
            doc.put("resolutionSpeed", resolutionSpeed);
            doc.put("experience", experience);
            doc.put("comments", comment);
            doc.put("date", today);

            mongoTemplate.insert(doc, "feedbacks");
            System.out.println(">>> [MONGODB FEEDBACK SAVED] Collection 'feedbacks' | Tracking: " + tracking + " | Citizen: " + cName + " | Rating: " + rating);

            Map<String, Object> res = new HashMap<>();
            res.put("success", true);
            res.put("updated", false);
            res.put("id", doc.get("_id") != null ? doc.get("_id").toString() : "");
            res.put("message", "Feedback recorded successfully in MongoDB database (roadfix_db)!");
            return ResponseEntity.ok(res);
        } catch (Exception e) {
            invalidateMongoCache();
            System.err.println("MongoDB submitFeedback error: " + e.getMessage());
            Map<String, Object> err = new HashMap<>();
            err.put("success", false);
            err.put("message", "Failed to save feedback to MongoDB: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(err);
        }
    }

    @PutMapping("/feedback/{id}")
    public ResponseEntity<?> updateFeedback(@PathVariable String id, @RequestBody Map<String, Object> body) {
        if (!isMongoConnected()) {
            return mongoUnavailableResponse();
        }
        try {
            String cleanId = id != null ? id.trim() : "";
            Query query = new Query(Criteria.where("_id").is(cleanId));
            Document existing = mongoTemplate.findOne(query, Document.class, "feedbacks");
            if (existing == null && org.bson.types.ObjectId.isValid(cleanId)) {
                query = new Query(Criteria.where("_id").is(new org.bson.types.ObjectId(cleanId)));
                existing = mongoTemplate.findOne(query, Document.class, "feedbacks");
            }
            if (existing == null) {
                return ResponseEntity.notFound().build();
            }

            String comment = body.get("comments") != null ? body.get("comments").toString().trim() :
                            (body.get("comment") != null ? body.get("comment").toString().trim() : "");
            if (comment.isEmpty()) {
                return errorResponse(HttpStatus.BAD_REQUEST, "Feedback comments cannot be empty.");
            }
            int rating = 5;
            if (body.get("rating") != null) {
                try {
                    rating = Math.max(1, Math.min(5, Integer.parseInt(body.get("rating").toString())));
                } catch (Exception ignored) {}
            }

            Update update = new Update()
                .set("rating", rating)
                .set("comments", comment)
                .set("date", LocalDate.now().toString());
            if (body.get("resolutionSpeed") != null) update.set("resolutionSpeed", body.get("resolutionSpeed").toString());
            if (body.get("experience") != null) update.set("experience", body.get("experience").toString());
            if (body.get("citizenName") != null && !body.get("citizenName").toString().isBlank()) {
                update.set("citizenName", body.get("citizenName").toString().trim());
            }
            if (body.get("citizenEmail") != null) {
                String cEmail = body.get("citizenEmail").toString().trim().toLowerCase();
                if (!cEmail.isEmpty() && !isValidEmail(cEmail)) {
                    return errorResponse(HttpStatus.BAD_REQUEST, "Please provide a valid email address containing '@'.");
                }
                update.set("citizenEmail", cEmail);
            }

            mongoTemplate.updateFirst(query, update, "feedbacks");
            System.out.println(">>> [MONGODB FEEDBACK EDITED] ID: " + cleanId + " | Rating: " + rating);

            Map<String, Object> res = new HashMap<>();
            res.put("success", true);
            res.put("updated", true);
            res.put("id", cleanId);
            res.put("message", "Your review has been updated successfully!");
            return ResponseEntity.ok(res);
        } catch (Exception e) {
            invalidateMongoCache();
            return errorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to update feedback: " + e.getMessage());
        }
    }

    @GetMapping("/feedback")
    public ResponseEntity<?> getFeedbacks() {
        if (!isMongoConnected()) {
            return mongoUnavailableResponse();
        }
        try {
            Query query = new Query().with(Sort.by(Sort.Direction.DESC, "date", "_id"));
            List<Document> list = mongoTemplate.find(query, Document.class, "feedbacks");
            List<Map<String, Object>> result = new ArrayList<>();
            for (Document doc : list) {
                Map<String, Object> item = new LinkedHashMap<>();
                for (Map.Entry<String, Object> entry : doc.entrySet()) {
                    if ("_id".equals(entry.getKey()) && entry.getValue() != null) {
                        item.put("id", entry.getValue().toString());
                    } else {
                        item.put(entry.getKey(), entry.getValue());
                    }
                }
                result.add(item);
            }
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            invalidateMongoCache();
            System.err.println("MongoDB get feedbacks error: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Collections.emptyList());
        }
    }

    @DeleteMapping("/feedback/{id}")
    public ResponseEntity<?> deleteFeedback(@PathVariable String id) {
        if (!isMongoConnected()) {
            return mongoUnavailableResponse();
        }
        try {
            String cleanId = id != null ? id.trim() : "";
            Query query = new Query(Criteria.where("_id").is(cleanId));
            long deleted = mongoTemplate.remove(query, "feedbacks").getDeletedCount();
            if (deleted == 0 && org.bson.types.ObjectId.isValid(cleanId)) {
                query = new Query(Criteria.where("_id").is(new org.bson.types.ObjectId(cleanId)));
                deleted = mongoTemplate.remove(query, "feedbacks").getDeletedCount();
            }
            if (deleted == 0) {
                return ResponseEntity.notFound().build();
            }
            return ResponseEntity.ok(Map.of("success", true, "deletedId", cleanId));
        } catch (Exception e) {
            invalidateMongoCache();
            return errorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to delete feedback: " + e.getMessage());
        }
    }

    // =========================================================================
    // 4. CAROUSEL SLIDES (MongoDB: slides collection)
    // =========================================================================

    private List<Map<String, Object>> getDefaultSlidesList() {
        List<Map<String, Object>> defaults = new ArrayList<>();

        Map<String, Object> s1 = new LinkedHashMap<>();
        s1.put("id", 1);
        s1.put("tag", "🤖 AI-Powered Road Hazard Detection");
        s1.put("title", "Transforming Urban Safety With <span style='color:var(--accent);'>Smart RoadFix AI</span>");
        s1.put("desc", "Detect potholes, overflowing stormwater drains, and road damages instantly with automated computer vision hazard scoring and GPS coordinates.");
        s1.put("image", "https://images.unsplash.com/photo-1515162816999-a0c47dc192f7?w=1600&auto=format&fit=crop&q=80");
        s1.put("btn1Text", "📸 Report Road Issue");
        s1.put("btn1Link", "report.html");
        s1.put("btn2Text", "🔍 Live Progress Tracker");
        s1.put("btn2Link", "track.html");
        defaults.add(s1);

        Map<String, Object> s2 = new LinkedHashMap<>();
        s2.put("id", 2);
        s2.put("tag", "👷 48-Hour Municipal Dispatch Commitment");
        s2.put("title", "Rapid Field Repairs & <span style='color:var(--accent);'>Verified Work Orders</span>");
        s2.put("desc", "Automated task routing to Roads & Infrastructure, Sanitation, and Electrical municipal squads with photographic proof of completion.");
        s2.put("image", "https://images.unsplash.com/photo-1584467735871-8e85353a8413?w=1600&auto=format&fit=crop&q=80");
        s2.put("btn1Text", "👷 Field Staff Panel");
        s2.put("btn1Link", "staff.html");
        s2.put("btn2Text", "📋 View Public Issues");
        s2.put("btn2Link", "complaints.html");
        defaults.add(s2);

        Map<String, Object> s3 = new LinkedHashMap<>();
        s3.put("id", 3);
        s3.put("tag", "💡 Electrical & Street Lighting");
        s3.put("title", "Active Night Monitoring & <span style='color:var(--accent);'>Dark Zone Elimination</span>");
        s3.put("desc", "Swift replacement of damaged luminaires, faulty wiring, and non-functional municipal streetlights to safeguard commuter transit.");
        s3.put("image", "https://images.unsplash.com/photo-1509198397868-475647b2a1e5?w=1600&auto=format&fit=crop&q=80");
        s3.put("btn1Text", "👤 Citizen Dashboard");
        s3.put("btn1Link", "citizen.html");
        s3.put("btn2Text", "🛡️ Admin Command Center");
        s3.put("btn2Link", "admin.html");
        defaults.add(s3);

        Map<String, Object> s4 = new LinkedHashMap<>();
        s4.put("id", 4);
        s4.put("tag", "🌊 Stormwater Drainage & Flood Control");
        s4.put("title", "Preventing Waterlogging & <span style='color:var(--accent);'>Protecting City Roads</span>");
        s4.put("desc", "Immediate desilting and clearing of blocked storm drains to stop road erosion, pedestrian hazards, and vehicular hydroplaning.");
        s4.put("image", "https://images.unsplash.com/photo-1547683905-f686c993aae5?w=1600&auto=format&fit=crop&q=80");
        s4.put("btn1Text", "⭐ Submit Service Rating");
        s4.put("btn1Link", "feedback.html");
        s4.put("btn2Text", "🔑 Sign In to Portal");
        s4.put("btn2Link", "login.html");
        defaults.add(s4);

        return defaults;
    }

    @GetMapping("/slides")
    public ResponseEntity<?> getSlides() {
        if (!isMongoConnected()) {
            return ResponseEntity.ok(getDefaultSlidesList());
        }
        try {
            Query query = new Query().with(Sort.by(Sort.Direction.ASC, "id"));
            List<Document> docs = mongoTemplate.find(query, Document.class, "slides");
            if (docs.isEmpty()) {
                List<Map<String, Object>> defaults = getDefaultSlidesList();
                for (Map<String, Object> s : defaults) {
                    mongoTemplate.save(new Document(s), "slides");
                }
                return ResponseEntity.ok(defaults);
            }
            List<Map<String, Object>> result = new ArrayList<>();
            for (Document doc : docs) {
                Map<String, Object> item = new LinkedHashMap<>(doc);
                item.remove("_id");
                result.add(item);
            }
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            return ResponseEntity.ok(getDefaultSlidesList());
        }
    }

    @PutMapping("/slides/{index}")
    public ResponseEntity<?> updateSlide(@PathVariable int index, @RequestBody Map<String, Object> slideData) {
        if (!isMongoConnected()) {
            return mongoUnavailableResponse();
        }
        try {
            int slideId = index + 1;
            Query query = new Query(Criteria.where("id").is(slideId));
            Update update = new Update();
            if (slideData.containsKey("tag")) update.set("tag", slideData.get("tag"));
            if (slideData.containsKey("title")) update.set("title", slideData.get("title"));
            if (slideData.containsKey("desc")) update.set("desc", slideData.get("desc"));
            if (slideData.containsKey("image")) update.set("image", slideData.get("image"));
            mongoTemplate.upsert(query, update, "slides");
            return getSlides();
        } catch (Exception e) {
            invalidateMongoCache();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("success", false, "message", e.getMessage()));
        }
    }

    @PostMapping("/slides/reset")
    public ResponseEntity<?> resetSlides() {
        if (!isMongoConnected()) {
            return mongoUnavailableResponse();
        }
        try {
            mongoTemplate.remove(new Query(), "slides");
            List<Map<String, Object>> defaults = getDefaultSlidesList();
            for (Map<String, Object> s : defaults) {
                mongoTemplate.save(new Document(s), "slides");
            }
            return ResponseEntity.ok(defaults);
        } catch (Exception e) {
            invalidateMongoCache();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("success", false, "message", e.getMessage()));
        }
    }

    // =========================================================================
    // 5. REAL-TIME METRICS & DATABASE STATUS
    // =========================================================================

    @GetMapping("/complaints/stats")
    public ResponseEntity<?> getStats() {
        if (!isMongoConnected()) {
            return mongoUnavailableResponse();
        }
        try {
            List<Complaint> all = mongoTemplate.findAll(Complaint.class, "issues");
            List<Document> feedbacks = mongoTemplate.findAll(Document.class, "feedbacks");

            long submitted = all.stream().filter(c -> "SUBMITTED".equalsIgnoreCase(c.getStatus())).count();
            long verified = all.stream().filter(c -> "VERIFIED".equalsIgnoreCase(c.getStatus())).count();
            long assigned = all.stream().filter(c -> "ASSIGNED".equalsIgnoreCase(c.getStatus())).count();
            long inProgress = all.stream().filter(c -> "IN_PROGRESS".equalsIgnoreCase(c.getStatus())).count();
            long resolved = all.stream().filter(c -> "RESOLVED".equalsIgnoreCase(c.getStatus())).count();
            long rejected = all.stream().filter(c -> "REJECTED".equalsIgnoreCase(c.getStatus())).count();

            double avgRating = 0.0;
            if (!feedbacks.isEmpty()) {
                double sum = 0;
                int count = 0;
                for (Document fb : feedbacks) {
                    Object r = fb.get("rating");
                    if (r instanceof Number) {
                        sum += ((Number) r).doubleValue();
                        count++;
                    }
                }
                if (count > 0) {
                    avgRating = Math.round((sum / count) * 10.0) / 10.0;
                }
            }

            Map<String, Object> stats = new HashMap<>();
            stats.put("totalIssues", all.size());
            stats.put("submitted", submitted);
            stats.put("verified", verified);
            stats.put("assigned", assigned);
            stats.put("inProgress", inProgress);
            stats.put("resolved", resolved);
            stats.put("rejected", rejected);
            stats.put("totalFeedbacks", feedbacks.size());
            stats.put("averageRating", avgRating);
            return ResponseEntity.ok(stats);
        } catch (Exception e) {
            invalidateMongoCache();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/database/status")
    public Map<String, Object> getDatabaseStatus() {
        invalidateMongoCache(); // Force fresh live ping when status is explicitly requested
        boolean mongo = isMongoConnected();
        String uri = getMongoUri();

        Map<String, Object> status = new HashMap<>();
        status.put("status", mongo ? "ACTIVE" : "DISCONNECTED");
        status.put("connected", mongo);
        status.put("mongoConnected", mongo);

        if (uri.contains("<") && uri.contains(">")) {
            status.put("error", "MONGODB_URI has '<>' placeholder. Replace '<>' with your actual database password in .env (without brackets).");
        } else if (!mongo && uri.contains("mongodb+srv://")) {
            status.put("error", "Cannot connect to MongoDB Atlas. Check: 1) Password & cluster URI in .env, 2) IP Access is set to 'Allow From Anywhere' (0.0.0.0/0) in Atlas, 3) Internet connectivity.");
        } else if (!mongo) {
            status.put("error", "Local MongoDB server (port 27017) not running. Start mongod or configure MongoDB Atlas in .env");
        }

        String dbName = "roadfix_db";
        long totalUsers = 0;
        long totalComplaints = 0;
        long totalFeedbacks = 0;

        if (mongo) {
            try {
                dbName = mongoTemplate.getDb().getName();
                totalUsers = mongoTemplate.count(new Query(), "users");
                totalComplaints = mongoTemplate.count(new Query(), "issues");
                totalFeedbacks = mongoTemplate.count(new Query(), "feedbacks");
            } catch (Exception e) {
                status.put("error", e.getMessage());
            }
        }

        status.put("databaseEngine", mongo ? "MongoDB Database Engine (" + dbName + " Active)" : "MongoDB Disconnected");
        status.put("databaseName", dbName);
        status.put("totalUsers", totalUsers);
        status.put("totalComplaints", totalComplaints);
        status.put("totalFeedbacks", totalFeedbacks);
        status.put("activeStore", mongo ? "MongoDB Collections: users, issues, feedbacks, work_proofs, slides" : "Disconnected");
        status.put("collections", Arrays.asList("users", "issues", "feedbacks", "work_proofs", "slides"));
        status.put("lastCheck", new Date().toString());
        return status;
    }
}
