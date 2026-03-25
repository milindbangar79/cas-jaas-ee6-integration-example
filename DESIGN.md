# Design Documentation: CAS JAAS EE6 Integration Example

## 1. Overview

This project demonstrates how to integrate a **Java EE 6** web application (deployed on **JBoss EAP 6.2 / AS 7**) with **Jasig CAS Single Sign-On** (SSO) server using **JAAS (Java Authentication and Authorization Service)**. It also demonstrates a dual authentication strategy allowing both **CAS SSO** and **HTTP Basic Authentication** to coexist on the same application.

---

## 2. Architecture

### 2.1 High-Level Architecture

```
Client (Browser / REST client)
        |
        v
+---------------------------+
|     JBoss EAP 6.2         |
|                           |
|  +-----------------------+|
|  | Filter Chain          ||
|  | 1. BasicAuthFilter    ||  <-- HTTP Basic Auth (for REST/API clients)
|  | 2. CAS SingleSignOut  ||  <-- CAS session invalidation
|  | 3. CASWebAuthFilter   ||  <-- Processes CAS ticket at /login/cas
|  | 4. CASAuthFilter      ||  <-- Redirects unauthenticated users to CAS
|  +-----------------------+|
|           |               |
|  +-----------------+      |
|  | Security Domain |      |  <-- CasSecurityDomain (JAAS)
|  | (JAAS)          |      |
|  | - CasLoginModule|      |  <-- Validates CAS service tickets
|  | - CustomLogin   |      |  <-- HTTP Basic Auth credential check
|  +-----------------+      |
|           |               |
|  +-----------------+      |
|  | App Resources   |      |
|  | - /             |      |  (index.jsp - public)
|  | - /secured-srv  |      |  (role: user)
|  | - /rest/test/   |      |  (public & secured endpoints)
|  +-----------------+      |
+---------------------------+
        |
        v (CAS redirect when not authenticated)
+-------------------+
|   CAS SSO Server  |
|  (e.g., JBoss SSO)|
+-------------------+
```

### 2.2 Authentication Flow

#### CAS SSO Flow (Browser)
```
1. User accesses /secured-servlet
2. CASAuthenticationFilter detects no authenticated session → redirects to CAS server login page
3. User authenticates at CAS server → CAS redirects back to /login/cas?ticket=ST-xxx
4. CASWebAuthenticationFilter intercepts /login/cas, calls request.login(service, ticket)
5. JAAS CasSecurityDomain invokes CustomCasLoginModule
6. CustomCasLoginModule.preLogin() validates service URL starts with http(s)://
7. CasLoginModule validates the service ticket against the CAS server
8. On success, user principal and roles are established in the session
9. CasLoginServlet redirects user to / (home page)
```

#### HTTP Basic Authentication Flow (REST/API clients)
```
1. Client sends request with header: Authorization: Basic base64(username:password)
2. BasicAuthenticationFilter intercepts ALL requests (url-pattern: /*)
3. Filter decodes Base64 credentials
4. Calls request.login(username, password)
5. JAAS CasSecurityDomain invokes CustomLoginModule
6. CustomLoginModule.getUsersPassword() returns the expected password for comparison
7. CustomLoginModule.getRoleSets() assigns httpBasicUser role
8. On success, the request proceeds with authenticated principal
```

---

## 3. Component Design

### 3.1 `CustomCasLoginModule`
**Package:** `com.krzyzanek.casjaas`
**Extends:** `org.jasig.cas.client.jaas.CasLoginModule`

**Purpose:** Extends the Jasig CAS JAAS login module to add a pre-login validation step. It checks that the `service` parameter (the application URL) starts with `http://` or `https://`. This prevents the CAS login module from being triggered for non-web authentication requests (e.g., HTTP Basic Auth logins where the "service" is a username).

**Key Method:**
- `preLogin()`: Returns `false` (skips this module) if the service URL does not start with `http://` or `https://`, allowing other login modules in the chain to handle the request.

**Design Decision:** Using `preLogin()` hook (rather than a separate login module) allows the CAS module to self-select based on the authentication context, enabling JAAS stacking with `CustomLoginModule`.

---

### 3.2 `CustomLoginModule`
**Package:** `com.krzyzanek.casjaas`
**Extends:** `org.jboss.security.auth.spi.UsernamePasswordLoginModule`

**Purpose:** A simple JAAS login module for HTTP Basic Authentication. Validates credentials and assigns a fixed role (`httpBasicUser`) to all successfully authenticated users.

**Key Methods:**
- `getUsersPassword()`: Returns the expected password used for credential comparison by the parent class.
- `getRoleSets()`: Returns a single `Roles` group containing the `httpBasicUser` principal.

**Note:** This module is intentionally simplified for demonstration. In production, `getUsersPassword()` must consult a real credential store (database, LDAP, etc.).

---

### 3.3 `BasicAuthenticationFilter`
**Package:** `com.krzyzanek.casjaas.filter`
**Implements:** `javax.servlet.Filter`

**Purpose:** A servlet filter that intercepts all incoming HTTP requests, detects the `Authorization: Basic ...` header, decodes Base64 credentials, and calls `request.login(username, password)` to trigger JAAS authentication.

**Filter Chain Position:** Must run before CAS filters so Basic Auth requests are authenticated before CAS redirects kick in.

**Error Handling:** Returns HTTP 403 (Forbidden) on authentication failure.

---

### 3.4 `CasLoginServlet`
**Package:** `com.krzyzanek.casjaas.servlet`
**URL Pattern:** `/login/cas`

**Purpose:** Acts as the CAS callback endpoint. After successful CAS ticket validation by the filter chain, this servlet redirects the user to the home page (`/`). If the user principal is null (authentication was not successful), it redirects back to `/login/cas` to re-trigger the CAS authentication filters.

**Note:** The CAS filters (`CASWebAuthenticationFilter` and `CASAuthenticationFilter`) are mapped to the same `/login/cas` URL and run before this servlet, performing the actual ticket validation via `request.login()`.

---

### 3.5 `SecuredServlet`
**Package:** `com.krzyzanek.casjaas.servlet`
**URL Pattern:** `/secured-servlet`

**Purpose:** A servlet secured via the `@ServletSecurity` annotation requiring the `user` role. Demonstrates EE6 annotation-based servlet security. Displays the currently authenticated user's name.

---

### 3.6 JAX-RS REST Layer
**Package:** `com.krzyzanek.casjaas.rest`

**Components:**
- `JaxRsActivator`: Activates JAX-RS with base path `/rest` using the EE6 `@ApplicationPath` annotation (no `web.xml` servlet entry needed).
- `TestRestService`: Provides two endpoints:
  - `GET /rest/test/public` — public, no authentication required (`@PermitAll`)
  - `GET /rest/test/secure` — secured, requires `user` or `httpBasicUser` role (`@RolesAllowed`)

---

## 4. Security Domain Configuration (JAAS)

The `CasSecurityDomain` is configured in JBoss `standalone.xml` using a **JAAS login module stack**:

| Order | Login Module | Flag | Purpose |
|-------|-------------|------|---------|
| 1 | `CustomCasLoginModule` | `OPTIONAL` | Validates CAS service tickets; skips if service is not http(s) |
| 2 | `CustomLoginModule` | `OPTIONAL` | Validates HTTP Basic Auth credentials |

Both modules are marked `OPTIONAL` so that a failure in one does not prevent the other from succeeding (JAAS stacking).

---

## 5. Web Application Configuration (`web.xml`)

| Configuration | Value | Purpose |
|--------------|-------|---------|
| `auth-method` | `FORM` | Enables form-based login redirect to `/login/cas` |
| `form-login-page` | `/login/cas` | CAS callback URL |
| `form-error-page` | `/` | Redirect on login failure |
| `resteasy.role.based.security` | `true` | Enables `@RolesAllowed` on JAX-RS resources |
| Security roles | `user`, `httpBasicUser` | Declared roles available for authorization |

---

## 6. Deployment

### 6.1 Local (JBoss EAP 6.2 / AS 7)
1. Configure `CasSecurityDomain` in `standalone.xml`
2. Build: `mvn clean package`
3. Deploy the generated WAR to JBoss

### 6.2 OpenShift
- Uses the `openshift` Maven profile
- Deploys as `ROOT.war` to the `deployments/` directory
- Server name is auto-configured from `${env.OPENSHIFT_APP_DNS}`

---

## 7. Dependency Overview

| Dependency | Scope | Purpose |
|-----------|-------|---------|
| `jboss-javaee-6.0` | provided | Java EE 6 APIs (Servlet, JAX-RS, etc.) |
| `cas-client-core` | compile | Jasig CAS client (filters, login modules, utilities) |
| `commons-codec` | compile | Base64 decoding for HTTP Basic Auth |
| `picketbox` | provided | JBoss `UsernamePasswordLoginModule` base class |

---

## 8. Identified Issues and Fixes

### Issue 1 — CRITICAL: Filter Continues Processing After Authentication Failure
**File:** `BasicAuthenticationFilter.java:60`
**Description:** After calling `response.sendError(SC_FORBIDDEN, ...)` on authentication failure, the filter calls `chain.doFilter(req, resp)` allowing the request to continue down the filter chain. This can lead to unauthorized access or double-response errors.
**Fix:** Add `return` immediately after `response.sendError(...)`.

### Issue 2 — BUG: Invalid Servlet URL Pattern
**File:** `web.xml:80, 87`
**Description:** Filter mappings use `<url-pattern>*</url-pattern>`. The Servlet specification requires wildcard patterns to start with `/`, i.e., `/*`. The pattern `*` is invalid and behavior is container-dependent.
**Fix:** Change `*` to `/*` in both `BasicAuthenticationFilter` and `CAS Single Sign Out Filter` mappings.

### Issue 3 — BUG: Hardcoded CAS Server Login URL
**File:** `web.xml:73`
**Description:** `casServerLoginUrl` is hardcoded to `https://sso-dev.jboss.org/login`. This couples the WAR to a specific environment and cannot be overridden at build time.
**Fix:** Use a Maven property `${cas.property.casServerLoginUrl}` and define a default in `pom.xml`.

### Issue 4 — BUG: Missing Charset in Base64 Decode
**File:** `BasicAuthenticationFilter.java:47`
**Description:** `new String(decoded)` uses the JVM default charset which may differ across platforms. HTTP Basic Auth credentials are expected to be UTF-8 (RFC 7617).
**Fix:** Use `new String(decoded, StandardCharsets.UTF_8)`.

### Issue 5 — BUG: Potential NullPointerException in Secured REST Endpoint
**File:** `TestRestService.java:33`
**Description:** `principal.getName()` is called without checking if `principal` is null. Although `@RolesAllowed` should enforce authentication, a misconfigured security context could result in a null principal and an unhandled NPE.
**Fix:** Guard with a null check before calling `getName()`.

### Issue 6 — SECURITY: HTTP Used for Maven Repository
**File:** `pom.xml:14`
**Description:** The Red Hat Maven repository uses `http://` instead of `https://`. This exposes the build to potential man-in-the-middle attacks where malicious artifacts could be injected.
**Fix:** Change to `https://maven.repository.redhat.com/techpreview/all`.

---

## 9. URL Reference

| URL | Auth Required | Description |
|-----|--------------|-------------|
| `/` | No | Home page; shows current user (N/A if unauthenticated) |
| `/login/cas` | No (triggers CAS) | CAS login callback endpoint |
| `/secured-servlet` | Yes (`user` role) | Secured servlet example |
| `/rest/test/public` | No | Public REST endpoint |
| `/rest/test/secure` | Yes (`user` or `httpBasicUser`) | Secured REST endpoint |
