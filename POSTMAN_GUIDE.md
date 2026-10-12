# 📮 Postman Collection - Profile Service API

## 📁 Files Created

1. **`Profile-Service-API.postman_collection.json`** - Complete API collection
2. **`Profile-Service-Local.postman_environment.json`** - Local environment configuration

---

## 🚀 Quick Start

### 1. Import vào Postman

#### Option A: Import Collection
1. Mở Postman
2. Click **Import** button
3. Chọn file `Profile-Service-API.postman_collection.json`
4. Click **Import**

#### Option B: Drag & Drop
1. Mở Postman
2. Kéo file `Profile-Service-API.postman_collection.json` vào Postman window
3. Collection sẽ tự động import

### 2. Import Environment (Optional)
1. Click **Import** button
2. Chọn file `Profile-Service-Local.postman_environment.json`
3. Click **Import**
4. Select environment từ dropdown (top-right corner)

---

## 📋 Collection Structure

### 1. Authentication (2 endpoints) 🔑
- ✅ **Login** - `POST /authentication/login`
  - Auto-saves access token to environment
- ✅ **Logout** - `POST /authentication/logout` 🔒
  - Auto-clears access token from environment

### 2. User Management (4 endpoints)
- ✅ **Register User** - `POST /users/register`
- ✅ **Get My Profile** - `GET /users/my-profile` 🔒
- ✅ **Update Profile** - `PUT /users` 🔒
- ✅ **Remove User** - `PATCH /users/remove/:id`

### 3. Password Management (2 endpoints)
- ✅ **Change Password** - `POST /users/change-password` 🔒
- ✅ **Forgot Password** - `POST /users/forgot-password`

### 4. File Upload (1 endpoint)
- ✅ **Update Avatar** - `POST /users/update-avatar` 🔒
  - **Max file size**: 100MB
  - **Format**: multipart/form-data

### 5. User Search & Lookup (3 endpoints)
- ✅ **Search Users by Email** - `GET /users?email=...`
- ✅ **Get User by UserId** - `GET /users?userId=...`
- ✅ **Get Users Bulk** - `POST /users/bulk`

### 6. Health Check (2 endpoints)
- ✅ **Swagger UI** - `GET /swagger-ui.html`
- ✅ **API Docs (JSON)** - `GET /api-docs`

🔒 = Requires authentication  
🔑 = Authentication endpoint

---

## ⚙️ Configuration

### Environment Variables

| Variable | Default Value | Description |
|----------|---------------|-------------|
| `baseUrl` | `http://localhost:8082/profile` | Base URL for Profile Service |
| `accessToken` | (empty) | JWT access token for authenticated requests |
| `keycloakUrl` | `http://localhost:8080` | Keycloak server URL |
| `realm` | `your-realm` | Keycloak realm name |

### Update Environment Variables

1. Click **Environments** tab (left sidebar)
2. Select **Profile Service Local**
3. Update values as needed
4. Click **Save**

---

## 🔐 Authentication

### Quick Start: Login Flow

**Step 1: Register a User** (if you don't have an account)
```
POST /users/register
Body: {
  "username": "testuser",
  "password": "Test123!",
  "email": "test@example.com",
  "firstName": "Test",
  "lastName": "User",
  "gender": "MALE",
  "role": "STUDENT"
}
```

**Step 2: Login**
```
POST /authentication/login
Body: {
  "username": "testuser",
  "password": "Test123!"
}
```

**Response:**
```json
{
  "result": {
    "accessToken": "eyJhbGciOiJSUzI1NiIsInR5cCI6IkpXVCJ9...",
    "refreshToken": "...",
    "expiresIn": 3600
  }
}
```

**✨ Automatic Token Management:**
- Access token is **automatically saved** to `{{accessToken}}` environment variable
- All authenticated endpoints will use this token automatically
- No manual copy-paste needed!

**Step 3: Use Authenticated Endpoints**
```
GET /users/my-profile
Authorization: Bearer {{accessToken}}  ← Automatically set!
```

**Step 4: Logout (when done)**
```
POST /authentication/logout
Authorization: Bearer {{accessToken}}
```

**✨ Automatic Cleanup:**
- Access token is **automatically cleared** from environment
- Session is invalidated on server

---

### Manual Token Management (if needed)

If automatic token management doesn't work:

1. **Copy token from Login response**
2. **Set environment variable**:
   - Go to **Environments** → **Profile Service Local**
   - Set `accessToken` = `<your-token-here>`
   - Click **Save**

3. **Or set in request**:
   - Go to **Authorization** tab
   - Type: **Bearer Token**
   - Token: Paste your token

---

### Authentication Flow Diagram

```
┌─────────────┐
│   Register  │ (Optional - if no account)
└──────┬──────┘
       │
       ▼
┌─────────────┐
│    Login    │ ──► Access Token (auto-saved to env)
└──────┬──────┘
       │
       ▼
┌─────────────┐
│  Use APIs   │ (Token auto-attached to requests)
│  - Profile  │
│  - Upload   │
│  - etc.     │
└──────┬──────┘
       │
       ▼
┌─────────────┐
│   Logout    │ ──► Token cleared (auto-removed from env)
└─────────────┘
```

---

### Token Expiration

**Default**: Tokens expire after 1 hour (3600 seconds)

**When token expires:**
1. You'll get `401 Unauthorized` error
2. Login again to get new token
3. Token is automatically updated in environment

**Tip**: Check token expiration in JWT payload:
```javascript
// Decode JWT at https://jwt.io
{
  "exp": 1733308800,  // Unix timestamp
  "iat": 1733305200,
  "sub": "user-id"
}
```

---

## 📝 Example Requests

### 1. Login

```json
POST /authentication/login

{
  "username": "john.doe",
  "password": "SecurePass123!"
}
```

**Response:**
```json
{
  "result": {
    "accessToken": "eyJhbGciOiJSUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiJ1c2VyLWlkIiwicHJlZmVycmVkX3VzZXJuYW1lIjoiam9obi5kb2UiLCJyb2xlcyI6WyJTVFVERU5UIl0sImV4cCI6MTczMzMwODgwMCwiaWF0IjoxNzMzMzA1MjAwfQ...",
    "refreshToken": "refresh-token-here",
    "expiresIn": 3600,
    "tokenType": "Bearer"
  }
}
```

**✨ Note**: Access token is automatically saved to `{{accessToken}}` environment variable!

### 2. Register New User

```json
POST /users/register

{
  "username": "john.doe",
  "password": "SecurePass123!",
  "email": "john.doe@example.com",
  "firstName": "John",
  "lastName": "Doe",
  "gender": "MALE",
  "role": "STUDENT"
}
```

**Response:**
```json
{
  "result": {
    "id": "uuid-here",
    "userId": "keycloak-user-id",
    "username": "john.doe",
    "email": "john.doe@example.com",
    "firstName": "John",
    "lastName": "Doe",
    "gender": "MALE",
    "role": "STUDENT",
    "status": "ACTIVE",
    "joinAt": "2025-12-04T08:50:00"
  }
}
```

### 2. Update Profile (Authenticated)

```json
PUT /users
Authorization: Bearer {{accessToken}}

{
  "firstName": "John Updated",
  "lastName": "Doe Updated",
  "gender": "MALE"
}
```

### 3. Upload Avatar (Authenticated)

```
POST /users/update-avatar
Authorization: Bearer {{accessToken}}
Content-Type: multipart/form-data

file: [select file, max 100MB]
```

### 4. Search Users by Email

```
GET /users?page=0&size=10&email=john
```

**Response:**
```json
{
  "result": {
    "data": [
      {
        "userId": "user-id-1",
        "email": "john.doe@example.com",
        "name": "John Doe",
        "avatar": "https://..."
      }
    ],
    "currentPage": 0,
    "totalElements": 1
  },
  "message": "User find by email: john"
}
```

### 5. Get Users Bulk

```json
POST /users/bulk

{
  "userIds": [
    "user-id-1",
    "user-id-2",
    "user-id-3"
  ]
}
```

---

## 🧪 Testing Scenarios

### Scenario 1: Complete Authentication Flow ⭐
1. ✅ **Register User** → Create new account
2. ✅ **Login** → Get access token (auto-saved)
3. ✅ **Get My Profile** → Verify token works
4. ✅ **Update Profile** → Test authenticated request
5. ✅ **Logout** → Clear token (auto-removed)
6. ✅ **Try Get My Profile** → Should get 401 Unauthorized

### Scenario 2: Complete User Registration Flow
1. ✅ **Register User** → Get user created
2. ✅ Login via Keycloak → Get access token
3. ✅ **Get My Profile** → Verify user data
4. ✅ **Update Profile** → Change name
5. ✅ **Update Avatar** → Upload image

### Scenario 2: Password Management
1. ✅ **Register User**
2. ✅ Login → Get token
3. ✅ **Change Password** → Update password
4. ✅ Logout & login with new password
5. ✅ **Forgot Password** → Request reset email

### Scenario 3: User Search
1. ✅ **Register** multiple users
2. ✅ **Search by Email** → Find users
3. ✅ **Get by UserId** → Get specific user
4. ✅ **Bulk Get** → Get multiple users

### Scenario 4: File Upload (100MB Limit)
1. ✅ Upload small file (< 1MB) → Success
2. ✅ Upload medium file (10-50MB) → Success
3. ✅ Upload large file (50-100MB) → Success
4. ❌ Upload oversized file (> 100MB) → HTTP 413 error

---

## 🔍 Common Issues & Solutions

### Issue 1: "Unauthorized" Error
**Problem**: Missing or invalid access token

**Solution**:
1. Check `accessToken` variable is set
2. Token might be expired → Get new token
3. Verify token format: `Bearer <token>`

### Issue 2: "Maximum upload size exceeded"
**Problem**: File > 100MB

**Solution**:
- Compress file or use smaller file
- Current limit: **100MB** (updated from 10MB)

### Issue 3: "Connection refused"
**Problem**: Service not running

**Solution**:
```bash
# Start the service
mvn spring-boot:run

# Or check if running
curl http://localhost:8082/profile/swagger-ui.html
```

### Issue 4: "Schema validation failed"
**Problem**: Database schema mismatch

**Solution**:
```bash
# Run migration script
mysql -u username -p database < openspec/changes/fix-basic-performance-issues/migration.sql
```

---

## 📊 Response Format

All endpoints return standardized `ApiResponse<T>` format:

```json
{
  "result": { ... },      // Response data (nullable)
  "message": "Success",   // Success/error message
  "code": 200            // HTTP status code (optional)
}
```

**Success Response:**
```json
{
  "result": {
    "id": "...",
    "username": "..."
  }
}
```

**Error Response:**
```json
{
  "message": "User not found",
  "code": 404
}
```

---

## 🎯 Tips & Best Practices

### 1. Use Environment Variables
- ✅ Set `baseUrl` for easy environment switching
- ✅ Store `accessToken` securely
- ✅ Don't commit tokens to git

### 2. Organize Requests
- ✅ Use folders for logical grouping
- ✅ Add descriptions to requests
- ✅ Save example responses

### 3. Test Automation
- ✅ Add test scripts to verify responses
- ✅ Use collection runner for batch testing
- ✅ Set up CI/CD integration

### 4. File Upload Testing
- ✅ Test with various file sizes (1MB, 10MB, 50MB, 100MB)
- ✅ Test with different file types (jpg, png, pdf)
- ✅ Verify 100MB limit enforcement

---

## 📚 Related Documentation

- **Swagger UI**: `http://localhost:8082/profile/swagger-ui.html`
- **API Docs**: `http://localhost:8082/profile/api-docs`
- **Project Docs**: `openspec/project.md`
- **Performance Fixes**: `openspec/changes/fix-basic-performance-issues/`

---

## 🆘 Support

If you encounter issues:
1. Check Swagger UI for latest API docs
2. Review application logs
3. Verify database connection
4. Check Keycloak configuration

---

**Collection Version**: 1.0.0  
**Last Updated**: 2025-12-04  
**File Upload Limit**: 100MB  
**Base URL**: `http://localhost:8082/profile`
