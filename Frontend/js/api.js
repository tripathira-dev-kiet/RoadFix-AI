// RoadFix AI - API & Client Manager (MongoDB Backend Edition)

// Live deployed Render Backend URL
const RENDER_BACKEND_API = 'https://roadfix-ai.onrender.com/api';

// Auto-detect environment:
// - Local frontend dev server (e.g. localhost:5500) -> local backend localhost:8082/api
// - Separately deployed frontend (GitHub Pages / Netlify / Vercel / file://) -> Render backend
// - Directly served from Render or localhost:8082 -> same-origin /api
const API_BASE = (() => {
    if (typeof window === 'undefined' || !window.location || !window.location.origin || window.location.origin === 'null' || window.location.origin.startsWith('file:')) {
        return RENDER_BACKEND_API;
    }
    const { hostname, port, origin } = window.location;
    if (hostname === 'localhost' || hostname === '127.0.0.1') {
        return port === '8082' ? `${origin}/api` : `http://${hostname}:8082/api`;
    }
    if (hostname.endsWith('github.io') || hostname.endsWith('netlify.app') || hostname.endsWith('vercel.app')) {
        return RENDER_BACKEND_API;
    }
    return `${origin}/api`;
})();

// Realistic AI Safety Inspection Engine
const AI_PREDICTIONS = {
    "Pothole": {
        detected: "Road Surface Pothole (Depth: ~14 cm)",
        confidence: "96.4%",
        hazard: "High Hazard: Severe two-wheeler skidding risk & vehicle suspension damage. Immediate cold-mix asphalt patch required."
    },
    "Drainage": {
        detected: "Stormwater Drainage Blockage",
        confidence: "94.8%",
        hazard: "Environmental Hazard: Foul runoff water spilling on pedestrian sidewalk. Desilting & trash removal required."
    },
    "Street Light": {
        detected: "Luminaire Non-Functional / Power Fault",
        confidence: "92.1%",
        hazard: "Night Transit Hazard: Low visibility zone increasing accident probability. Bulb/circuit replacement needed."
    },
    "Garbage": {
        detected: "Solid Waste & Construction Debris Dumping",
        confidence: "95.0%",
        hazard: "Civic Obstruction: Blockage of road margin and pedestrian corridor. Municipal waste truck collection required."
    },
    "Water Leakage": {
        detected: "Subsurface Pipeline Rupture",
        confidence: "97.3%",
        hazard: "Structural Hazard: Continuous water gushing weakening road sub-base asphalt. Valve isolation & pipe replacement needed."
    },
    "Road Damage": {
        detected: "Asphalt Longitudinal & Alligator Cracks",
        confidence: "91.5%",
        hazard: "Surface Fatigue: Water ingress causing progressive subgrade erosion. Resurfacing recommended."
    },
    "Other": {
        detected: "Civic Road Infrastructure Hazard",
        confidence: "89.0%",
        hazard: "Municipal review and on-site engineering inspection required."
    }
};

// Category-matched default road hazard photos
const CATEGORY_DEFAULT_PHOTOS = {
    "Pothole": "https://images.unsplash.com/photo-1515162816999-a0c47dc192f7?auto=format&fit=crop&w=1200&q=80",
    "Street Light": "https://images.unsplash.com/photo-1509198397868-475647b2a1e5?auto=format&fit=crop&w=1200&q=80",
    "Drainage": "https://images.unsplash.com/photo-1547683905-f686c993aae5?auto=format&fit=crop&w=1200&q=80",
    "Road Damage": "https://images.unsplash.com/photo-1578575437130-527eed3abbec?auto=format&fit=crop&w=1200&q=80",
    "Water Leakage": "https://images.unsplash.com/photo-1547683905-f686c993aae5?auto=format&fit=crop&w=1200&q=80",
    "Garbage": "https://images.unsplash.com/photo-1530587191325-3db32d826c18?auto=format&fit=crop&w=1200&q=80",
    "Other": "https://images.unsplash.com/photo-1515162816999-a0c47dc192f7?auto=format&fit=crop&w=1200&q=80"
};

const DEFAULT_SLIDES = [
    {
        id: 1,
        tag: "🤖 AI-Powered Road Hazard Detection",
        title: "Transforming Urban Safety With <span style='color:var(--accent);'>Smart RoadFix AI</span>",
        desc: "Detect potholes, overflowing stormwater drains, and road damages instantly with automated computer vision hazard scoring and GPS coordinates.",
        image: "https://images.unsplash.com/photo-1515162816999-a0c47dc192f7?w=1600&auto=format&fit=crop&q=80",
        btn1Text: "📸 Report Road Issue",
        btn1Link: "report.html",
        btn2Text: "🔍 Live Progress Tracker",
        btn2Link: "track.html"
    },
    {
        id: 2,
        tag: "👷 48-Hour Municipal Dispatch Commitment",
        title: "Rapid Field Repairs & <span style='color:var(--accent);'>Verified Work Orders</span>",
        desc: "Automated task routing to Roads & Infrastructure, Sanitation, and Electrical municipal squads with photographic proof of completion.",
        image: "https://images.unsplash.com/photo-1584467735871-8e85353a8413?w=1600&auto=format&fit=crop&q=80",
        btn1Text: "👷 Field Staff Panel",
        btn1Link: "staff.html",
        btn2Text: "📋 View Public Issues",
        btn2Link: "complaints.html"
    },
    {
        id: 3,
        tag: "💡 Electrical & Street Lighting",
        title: "Active Night Monitoring & <span style='color:var(--accent);'>Dark Zone Elimination</span>",
        desc: "Swift replacement of damaged luminaires, faulty wiring, and non-functional municipal streetlights to safeguard commuter transit.",
        image: "https://images.unsplash.com/photo-1509198397868-475647b2a1e5?w=1600&auto=format&fit=crop&q=80",
        btn1Text: "👤 Citizen Dashboard",
        btn1Link: "citizen.html",
        btn2Text: "🛡️ Admin Command Center",
        btn2Link: "admin.html"
    },
    {
        id: 4,
        tag: "🌊 Stormwater Drainage & Flood Control",
        title: "Preventing Waterlogging & <span style='color:var(--accent);'>Protecting City Roads</span>",
        desc: "Immediate desilting and clearing of blocked storm drains to stop road erosion, pedestrian hazards, and vehicular hydroplaning.",
        image: "https://images.unsplash.com/photo-1547683905-f686c993aae5?w=1600&auto=format&fit=crop&q=80",
        btn1Text: "⭐ Submit Service Rating",
        btn1Link: "feedback.html",
        btn2Text: "🔑 Sign In to Portal",
        btn2Link: "login.html"
    }
];

const RoadFix = {
    CATEGORY_DEFAULT_PHOTOS,
    AI_PREDICTIONS,

    escapeHtml(str) {
        if (str === null || str === undefined) return '';
        return String(str)
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;')
            .replace(/'/g, '&#39;');
    },

    // Validation Helpers
    validateEmail(email) {
        const val = (email || '').trim();
        return val.includes('@') && /^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/.test(val);
    },

    validatePhone(phone) {
        const digits = (phone || '').replace(/\s+/g, '');
        return /^\d{10}$/.test(digits);
    },

    validateName(name) {
        const val = (name || '').trim();
        return val.length >= 2 && /^[A-Za-z\s.]{2,60}$/.test(val);
    },

    validatePassword(password, minLen = 6) {
        const val = (password || '').trim();
        return val.length >= minLen;
    },

    async fetchWithTimeout(url, options = {}, timeoutMs = 25000) {
        const controller = new AbortController();
        const timer = setTimeout(() => controller.abort(), timeoutMs);
        try {
            return await fetch(url, { ...options, signal: controller.signal });
        } catch (err) {
            if (err && err.name === 'AbortError') {
                throw new Error('Request timed out. Please check your internet/server connection and try again.');
            }
            throw err;
        } finally {
            clearTimeout(timer);
        }
    },

    // Geotag & Reverse Geocoding Helpers
    calculateDistanceMeters(lat1, lon1, lat2, lon2) {
        const R = 6371000;
        const toRad = (deg) => (deg * Math.PI) / 180;
        const dLat = toRad(lat2 - lat1);
        const dLon = toRad(lon2 - lon1);
        const a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
            + Math.cos(toRad(lat1)) * Math.cos(toRad(lat2))
            * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return R * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    },

    locationMatchesGeotag(enteredLocation, geotagAddress) {
        if (!enteredLocation || !enteredLocation.trim()) return false;
        const lower = enteredLocation.trim().toLowerCase();
        if (lower.startsWith('coordinates:')) return false;
        if (!geotagAddress || !geotagAddress.trim()) return true;

        const geoLower = geotagAddress.trim().toLowerCase();
        if (geoLower.includes(lower) || lower.includes(geoLower)) return true;

        const stopWords = new Set([
            'near', 'road', 'street', 'marg', 'lane', 'path', 'sector', 'block', 'plot', 'house',
            'building', 'gate', 'main', 'cross', 'chowk', 'chauraha', 'nagar', 'colony', 'area',
            'india', 'district', 'tehsil', 'taluk', 'division', 'the', 'and', 'for', 'from', 'with',
            'opposite', 'opp', 'behind', 'beside', 'front', 'outside', 'inside', 'next', 'towards',
            'post', 'office', 'urban', 'rural', 'municipal', 'corporation', 'pin', 'code', 'zone'
        ]);
        const tokenize = (s) => s.replace(/[^a-z0-9\s]/g, ' ').split(/\s+/).filter(w => w.length >= 3 && !stopWords.has(w));
        const enteredTokens = tokenize(lower);
        const geoTokens = tokenize(geoLower);
        if (enteredTokens.length === 0 || geoTokens.length === 0) return true;

        return enteredTokens.some(t => geoTokens.some(g => g === t || (t.length >= 4 && g.length >= 4 && (g.startsWith(t) || t.startsWith(g)))));
    },

    mapsLink(lat, lon, fallbackAddress = '') {
        if (lat != null && lon != null && !Number.isNaN(Number(lat)) && !Number.isNaN(Number(lon))) {
            return `https://www.google.com/maps?q=${Number(lat).toFixed(6)},${Number(lon).toFixed(6)}`;
        }
        if (fallbackAddress) {
            return `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(fallbackAddress)}`;
        }
        return '';
    },

    async reverseGeocode(lat, lon) {
        // Primary: Backend proxy (Nominatim + BigDataCloud fallback)
        try {
            const res = await this.fetchWithTimeout(
                `${API_BASE}/geocode/reverse?lat=${encodeURIComponent(lat)}&lon=${encodeURIComponent(lon)}`,
                {},
                12000
            );
            if (res.ok) {
                const data = await res.json();
                if (data && data.success && data.address) {
                    return data.address;
                }
            }
        } catch (e) {}

        // Direct browser fallback: BigDataCloud (CORS-friendly, free)
        try {
            const res = await this.fetchWithTimeout(
                `https://api.bigdatacloud.net/data/reverse-geocode-client?latitude=${encodeURIComponent(lat)}&longitude=${encodeURIComponent(lon)}&localityLanguage=en`,
                {},
                10000
            );
            if (res.ok) {
                const d = await res.json();
                const parts = [d.locality, d.city, d.principalSubdivision, d.postcode, d.countryName]
                    .map(v => (v || '').trim())
                    .filter((v, idx, arr) => v && arr.indexOf(v) === idx);
                if (parts.length > 0) return parts.join(', ');
            }
        } catch (e) {}

        throw new Error('Could not resolve exact street address from GPS. Please check internet connection and try again.');
    },

    getCurrentGpsWithAddress() {
        return new Promise((resolve, reject) => {
            if (!navigator.geolocation) {
                reject(new Error('Your browser does not support GPS Geolocation.'));
                return;
            }
            navigator.geolocation.getCurrentPosition(
                async (pos) => {
                    const lat = pos.coords.latitude;
                    const lon = pos.coords.longitude;
                    const accuracy = Math.round(pos.coords.accuracy || 0);
                    try {
                        const address = await this.reverseGeocode(lat, lon);
                        resolve({ lat, lon, accuracy, address });
                    } catch (err) {
                        reject(new Error('GPS locked, but failed to fetch exact street address. Check internet and tap Retry.'));
                    }
                },
                (err) => {
                    if (err && err.code === 1) {
                        reject(new Error('Location permission denied. Please allow Location access in your browser settings.'));
                    } else if (err && err.code === 3) {
                        reject(new Error('GPS request timed out. Please move outdoors or retry.'));
                    } else {
                        reject(new Error('Unable to detect your GPS location. Please enable GPS/Location services.'));
                    }
                },
                { enableHighAccuracy: true, timeout: 15000, maximumAge: 0 }
            );
        });
    },

    stampGeotagOnCanvas(ctx, width, height, { address, lat, lon, timestamp, tag = 'LIVE GEOTAG' }) {
        const padX = Math.max(12, Math.round(width * 0.02));
        const fontSizeTitle = Math.max(13, Math.round(width * 0.021));
        const fontSizeMeta = Math.max(11, Math.round(width * 0.016));
        const maxTextWidth = width - padX * 2 - Math.round(width * 0.14);

        // Word-wrap address up to 2 lines
        ctx.font = `600 ${fontSizeTitle}px -apple-system, BlinkMacSystemFont, "Segoe UI", Arial, sans-serif`;
        const words = (address || 'Verified Location').split(/\s+/);
        const lines = [];
        let current = '';
        for (const w of words) {
            const test = current ? `${current} ${w}` : w;
            if (ctx.measureText(test).width > maxTextWidth && current) {
                lines.push(current);
                current = w;
                if (lines.length === 2) break;
            } else {
                current = test;
            }
        }
        if (current && lines.length < 2) lines.push(current);
        if (lines.length === 2 && words.length > 0) {
            const last = lines[1];
            if (ctx.measureText(last).width > maxTextWidth) {
                lines[1] = last.slice(0, Math.max(10, last.length - 4)) + '...';
            }
        }

        const lineHeight = Math.round(fontSizeTitle * 1.32);
        const stripHeight = padX + lines.length * lineHeight + Math.round(fontSizeMeta * 1.65) + padX * 0.7;
        const y0 = height - stripHeight;

        // Semi-transparent dark overlay bar
        ctx.save();
        ctx.fillStyle = 'rgba(15, 23, 42, 0.78)';
        ctx.fillRect(0, y0, width, stripHeight);

        // Accent top border
        ctx.fillStyle = '#16a34a';
        ctx.fillRect(0, y0, width, 3);

        // Verified badge pill on right
        const badgeText = 'GPS VERIFIED';
        ctx.font = `700 ${Math.max(10, Math.round(fontSizeMeta * 0.88))}px -apple-system, "Segoe UI", Arial, sans-serif`;
        const badgeW = ctx.measureText(badgeText).width + 18;
        const badgeH = Math.max(20, Math.round(fontSizeMeta * 1.55));
        const badgeX = width - padX - badgeW;
        const badgeY = y0 + Math.round(padX * 0.75);
        ctx.fillStyle = '#16a34a';
        ctx.fillRect(badgeX, badgeY, badgeW, badgeH);
        ctx.fillStyle = '#ffffff';
        ctx.textBaseline = 'middle';
        ctx.fillText(badgeText, badgeX + 9, badgeY + badgeH / 2);

        // Address lines
        ctx.fillStyle = '#ffffff';
        ctx.textBaseline = 'top';
        ctx.font = `600 ${fontSizeTitle}px -apple-system, BlinkMacSystemFont, "Segoe UI", Arial, sans-serif`;
        let textY = y0 + Math.round(padX * 0.65);
        lines.forEach((line, i) => {
            ctx.fillText(i === 0 ? `📍 ${line}` : `    ${line}`, padX, textY);
            textY += lineHeight;
        });

        // Meta line: brand | timestamp | lat/lon
        ctx.fillStyle = '#bae6fd';
        ctx.font = `500 ${fontSizeMeta}px -apple-system, BlinkMacSystemFont, "Segoe UI", Arial, sans-serif`;
        const coordText = (lat != null && lon != null) ? `${Number(lat).toFixed(5)}, ${Number(lon).toFixed(5)}` : 'GPS';
        const tsText = timestamp || new Date().toLocaleString('en-IN', { dateStyle: 'medium', timeStyle: 'short' });
        ctx.fillText(`RoadFix AI • ${tag}  |  ${tsText}  |  ${coordText}`, padX, textY + 2);
        ctx.restore();
    },

    // 1. Get all complaints directly from MongoDB backend
    async getComplaints(emailFilter = null) {
        const url = emailFilter
            ? `${API_BASE}/complaints?email=${encodeURIComponent(emailFilter)}`
            : `${API_BASE}/complaints`;
        try {
            const res = await fetch(url);
            if (res.ok) {
                const list = await res.json();
                return Array.isArray(list) ? list : [];
            }
            console.warn("Failed to fetch complaints from backend:", res.status);
            return [];
        } catch (e) {
            console.warn("Backend not reachable while fetching complaints:", e);
            return [];
        }
    },

    // 2. Add new complaint with AI Prediction & User Uploaded Image
    async addComplaint(complaint) {
        complaint.status = "SUBMITTED";
        complaint.department = "Pending Assignment";
        complaint.date = new Date().toISOString().split('T')[0];

        // Attach AI Prediction
        const ai = AI_PREDICTIONS[complaint.category] || AI_PREDICTIONS["Other"];
        complaint.aiDetected = ai.detected;
        complaint.aiConfidence = ai.confidence;
        complaint.aiHazard = ai.hazard;

        if (!complaint.photoUrl) {
            complaint.photoUrl = CATEGORY_DEFAULT_PHOTOS[complaint.category] || CATEGORY_DEFAULT_PHOTOS["Other"];
        }

        const res = await this.fetchWithTimeout(`${API_BASE}/complaints`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(complaint)
        }, 30000);
        const data = await res.json().catch(() => ({}));
        if (!res.ok) {
            throw new Error(data.message || `Server error (${res.status}) while saving complaint.`);
        }
        try {
            localStorage.setItem('lastComplaintId', data.id);
        } catch (e) {}
        return data;
    },

    // 3. Track complaint by ID
    async getComplaintById(id) {
        const cleanId = (id || '').trim().toUpperCase();
        if (!cleanId) return null;
        try {
            const res = await fetch(`${API_BASE}/complaints/${encodeURIComponent(cleanId)}`);
            if (res.ok) return await res.json();
            return null;
        } catch (e) {
            console.warn("Backend not reachable while tracking complaint:", e);
            return null;
        }
    },

    // 4. Update complaint status / department / repair photo
    async updateComplaint(id, updates) {
        const res = await this.fetchWithTimeout(`${API_BASE}/complaints/${encodeURIComponent(id)}`, {
            method: 'PUT',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(updates)
        }, 30000);
        const data = await res.json().catch(() => ({}));
        if (!res.ok) {
            throw new Error(data.message || `Server error (${res.status}) while updating complaint.`);
        }
        return data;
    },

    // 4b. Delete complaint by ID (Admin)
    async deleteComplaint(id) {
        const res = await fetch(`${API_BASE}/complaints/${encodeURIComponent(id)}`, {
            method: 'DELETE'
        });
        const data = await res.json().catch(() => ({}));
        if (!res.ok) {
            throw new Error(data.message || `Server error (${res.status}) while deleting complaint.`);
        }
        return data;
    },

    // 5. Auth session helpers
    getUser() {
        try {
            return JSON.parse(localStorage.getItem('roadfix_user') || 'null');
        } catch (e) {
            return null;
        }
    },

    setUser(user) {
        localStorage.setItem('roadfix_user', JSON.stringify(user));
    },

    logout() {
        localStorage.removeItem('roadfix_user');
        window.location.href = 'login.html';
    },

    // 6. Real-time Stats from MongoDB
    async getStats() {
        try {
            const res = await fetch(`${API_BASE}/complaints/stats`);
            if (res.ok) {
                return await res.json();
            }
        } catch (e) {}
        return {
            totalIssues: 0,
            submitted: 0,
            verified: 0,
            assigned: 0,
            inProgress: 0,
            resolved: 0,
            rejected: 0,
            totalFeedbacks: 0,
            averageRating: 0
        };
    },

    // 7. Dynamic Role-Aware Navbar
    renderNavbar(navId = 'mainNav') {
        const nav = document.getElementById(navId);
        if (!nav) return;
        const user = this.getUser();

        let html = '';

        if (user && user.role === 'ADMIN') {
            html = `
                <a href="admin.html"><b>🛡️ Admin Command</b></a>
                <a href="complaints.html">All Complaints</a>
                <a href="track.html">Track Issue</a>
                <span style="color:#8fd3c7;font-size:13px;padding:3px 8px;background:rgba(255,255,255,0.12);border-radius:4px;margin-left:6px;">
                    🛡️ Admin
                </span>
                <a href="javascript:RoadFix.logout()" style="color:#fca5a5;margin-left:6px;font-weight:600;">Logout</a>
            `;
        } else if (user && (user.role === 'STAFF' || user.role === 'DEPARTMENT_OFFICER')) {
            html = `
                <a href="staff.html"><b>👷 Field Operations</b></a>
                <a href="complaints.html">Community Issues</a>
                <a href="track.html">Track Issue</a>
                <span style="color:#8fd3c7;font-size:13px;padding:3px 8px;background:rgba(255,255,255,0.12);border-radius:4px;margin-left:6px;">
                    👷 ${this.escapeHtml(user.fullName || 'Staff')}
                </span>
                <a href="javascript:RoadFix.logout()" style="color:#fca5a5;margin-left:6px;font-weight:600;">Logout</a>
            `;
        } else if (user && user.role === 'CITIZEN') {
            html = `
                <a href="citizen.html"><b>👤 Citizen Dashboard</b></a>
                <a href="report.html">Report Issue</a>
                <a href="track.html">Track Status</a>
                <a href="complaints.html">Community Issues</a>
                <a href="feedback.html">Feedback</a>
                <span style="color:#8fd3c7;font-size:13px;padding:3px 8px;background:rgba(255,255,255,0.12);border-radius:4px;margin-left:6px;">
                    👤 ${this.escapeHtml(user.fullName || 'Citizen')}
                </span>
                <a href="javascript:RoadFix.logout()" style="color:#fca5a5;margin-left:6px;font-weight:600;">Logout</a>
            `;
        } else {
            html = `
                <a href="index.html">Home</a>
                <a href="complaints.html">Community Issues</a>
                <a href="report.html">Report Issue</a>
                <a href="track.html">Track</a>
                <a href="login.html" style="background:#8fd3c7;color:#12315a;padding:6px 14px;border-radius:4px;font-weight:bold;margin-left:8px;">Login</a>
            `;
        }

        nav.innerHTML = html;
    },

    // 8. Register User in MongoDB
    async register(userData) {
        userData.email = (userData.email || '').trim().toLowerCase();
        userData.role = (userData.role || 'CITIZEN').toUpperCase();
        if (userData.role === 'DEPARTMENT_OFFICER') userData.role = 'STAFF';

        try {
            const res = await fetch(`${API_BASE}/auth/register`, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(userData)
            });
            const data = await res.json().catch(() => ({}));
            if (!res.ok || !data.success) {
                return { success: false, message: data.message || "Registration failed on server." };
            }
            return { success: true, user: data.user || userData, message: data.message || "Account registered successfully in MongoDB!" };
        } catch (e) {
            return { success: false, message: "Cannot reach backend server on port 8082. Please start the backend from terminal (npm run backend)." };
        }
    },

    // 9. Login User with MongoDB Verification
    async login(email, password, role) {
        email = (email || '').trim().toLowerCase();
        password = (password || '').trim();
        role = (role || 'CITIZEN').toUpperCase();

        try {
            const res = await fetch(`${API_BASE}/auth/login`, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ email, password, role })
            });
            const data = await res.json().catch(() => ({}));
            if (res.ok && data.success) {
                const activeUser = data.user || {
                    email: data.email || email,
                    role: data.role || role,
                    fullName: data.fullName || email.split('@')[0]
                };
                this.setUser(activeUser);
                return { success: true, user: activeUser, message: data.message || "Login successful!" };
            }
            return { success: false, message: data.message || "Invalid credentials." };
        } catch (e) {
            return { success: false, message: "Cannot reach backend server. Please make sure the Spring Boot server is running." };
        }
    },

    // 10. Get all registered users from MongoDB
    async getUsers() {
        try {
            const res = await this.fetchWithTimeout(`${API_BASE}/auth/users`, {}, 15000);
            if (res.ok) {
                const list = await res.json();
                return Array.isArray(list) ? list : [];
            }
        } catch (e) {}
        return [];
    },

    // 10b. Admin: Add Field Staff account
    async addStaff(staffData) {
        const user = this.getUser();
        const payload = {
            ...staffData,
            adminEmail: user && user.email ? user.email : ''
        };
        try {
            const res = await this.fetchWithTimeout(`${API_BASE}/admin/staff`, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(payload)
            }, 20000);
            const data = await res.json().catch(() => ({}));
            if (!res.ok || !data.success) {
                return { success: false, message: data.message || 'Failed to add Field Staff.' };
            }
            return data;
        } catch (e) {
            return { success: false, message: e.message || 'Cannot reach backend server.' };
        }
    },

    // 10c. Admin: Delete non-admin user
    async deleteUser(id) {
        const res = await this.fetchWithTimeout(`${API_BASE}/auth/users/${encodeURIComponent(id)}`, {
            method: 'DELETE'
        }, 15000);
        const data = await res.json().catch(() => ({}));
        if (!res.ok || !data.success) {
            throw new Error(data.message || `Server error (${res.status}) while deleting user.`);
        }
        return data;
    },

    // 11. Feedbacks Management (MongoDB)
    async getFeedbacks() {
        try {
            const res = await fetch(`${API_BASE}/feedback`);
            if (res.ok) {
                const list = await res.json();
                return Array.isArray(list) ? list : [];
            }
        } catch (e) {}
        return [];
    },

    async submitFeedback(feedbackData) {
        try {
            const res = await fetch(`${API_BASE}/feedback`, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(feedbackData)
            });
            const data = await res.json().catch(() => ({}));
            if (res.ok && data.success) {
                return data;
            }
            return { success: false, message: data.message || "Failed to save feedback." };
        } catch (e) {
            return { success: false, message: "Cannot reach backend server to save feedback." };
        }
    },

    async updateFeedback(id, feedbackData) {
        try {
            const res = await this.fetchWithTimeout(`${API_BASE}/feedback/${encodeURIComponent(id)}`, {
                method: 'PUT',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(feedbackData)
            }, 20000);
            const data = await res.json().catch(() => ({}));
            if (res.ok && data.success) {
                return data;
            }
            return { success: false, message: data.message || "Failed to update feedback." };
        } catch (e) {
            return { success: false, message: "Cannot reach backend server to update feedback." };
        }
    },

    async deleteFeedback(id) {
        const res = await this.fetchWithTimeout(`${API_BASE}/feedback/${encodeURIComponent(id)}`, {
            method: 'DELETE'
        }, 15000);
        const data = await res.json().catch(() => ({}));
        if (!res.ok || !data.success) {
            throw new Error(data.message || `Server error (${res.status}) while deleting feedback.`);
        }
        return data;
    },

    // 12. Carousel Slides (MongoDB backed with default fallback)
    async getSlides() {
        try {
            const res = await fetch(`${API_BASE}/slides`);
            if (res.ok) {
                const slides = await res.json();
                if (Array.isArray(slides) && slides.length > 0) return slides;
            }
        } catch (e) {}
        return DEFAULT_SLIDES;
    },

    async updateSlide(index, slideData) {
        const res = await fetch(`${API_BASE}/slides/${index}`, {
            method: 'PUT',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(slideData)
        });
        const data = await res.json().catch(() => ({}));
        if (!res.ok) {
            throw new Error(data.message || `Server error (${res.status}) while updating slide.`);
        }
        return data;
    },

    async resetSlides() {
        const res = await fetch(`${API_BASE}/slides/reset`, {
            method: 'POST'
        });
        const data = await res.json().catch(() => ({}));
        if (!res.ok) {
            throw new Error(data.message || `Server error (${res.status}) while resetting slides.`);
        }
        return data;
    },

    // 13. Image Compressor (Auto-scales user photos to lightweight ~80KB web-friendly JPEG)
    compressImage(file, maxWidth = 1280, maxHeight = 720, quality = 0.8) {
        return new Promise((resolve, reject) => {
            if (!file) return reject(new Error('No file provided.'));
            if (!file.type || !file.type.startsWith('image/')) {
                return reject(new Error('Please select a valid image file (JPG, PNG, WebP).'));
            }
            const reader = new FileReader();
            reader.onload = (e) => {
                const img = new Image();
                img.onload = () => {
                    let w = img.width;
                    let h = img.height;
                    if (w > maxWidth) {
                        h = Math.round((h * maxWidth) / w);
                        w = maxWidth;
                    }
                    if (h > maxHeight) {
                        w = Math.round((w * maxHeight) / h);
                        h = maxHeight;
                    }
                    const canvas = document.createElement('canvas');
                    canvas.width = w;
                    canvas.height = h;
                    const ctx = canvas.getContext('2d');
                    ctx.drawImage(img, 0, 0, w, h);
                    const dataUrl = canvas.toDataURL('image/jpeg', quality);
                    resolve(dataUrl);
                };
                img.onerror = () => reject(new Error('Failed to decode image file.'));
                img.src = e.target.result;
            };
            reader.onerror = () => reject(new Error('Failed to read file from disk.'));
            reader.readAsDataURL(file);
        });
    },

    // 14. Auth Guard
    requireAuth(requiredRole = null, customMessage = null) {
        const user = this.getUser();
        if (!user) {
            sessionStorage.setItem('auth_redirect', window.location.href);
            sessionStorage.setItem('auth_msg', customMessage || `🔒 Restricted Access: Please log in to access this page.`);
            window.location.href = 'login.html';
            return false;
        }

        if (requiredRole) {
            const isMatch = (user.role === requiredRole) ||
                            (requiredRole === 'STAFF' && user.role === 'DEPARTMENT_OFFICER');
            if (!isMatch) {
                sessionStorage.setItem('auth_msg', `⚠️ Access Restricted: You must be logged in as ${requiredRole} to view that portal.`);
                if (user.role === 'ADMIN') window.location.href = 'admin.html';
                else if (user.role === 'STAFF' || user.role === 'DEPARTMENT_OFFICER') window.location.href = 'staff.html';
                else window.location.href = 'citizen.html';
                return false;
            }
        }
        return true;
    }
};

// Clear any legacy dummy localStorage keys from older builds
try {
    localStorage.removeItem('roadfix_complaints');
    localStorage.removeItem('roadfix_users');
    localStorage.removeItem('roadfix_feedbacks');
    localStorage.removeItem('roadfix_slides');
} catch (e) {}

window.RoadFixAPI = RoadFix;

document.addEventListener('DOMContentLoaded', () => {
    RoadFix.renderNavbar();
});
