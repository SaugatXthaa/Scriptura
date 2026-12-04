/* Standalone/demo backend stub.
 *
 * On the Base44 platform the SDK is injected as `globalThis.__B44_DB__` and
 * every view uses `const db = globalThis.__B44_DB__ || base44Stub` (imported
 * from here). The stub mirrors the FULL SDK surface the app touches so no
 * flow crashes on the static deploy (the old 2-method stub threw
 * "db.auth.logout is not a function" on sign-out and crashed every auth
 * form):
 *   - awaitable credential flows reject with a clear message → the login /
 *     register / reset forms show their error state instead of crashing
 *   - redirect / void flows (Google sign-in, logout, redirectToLogin,
 *     setToken) are safe no-ops
 *   - every entity collection answers empty, so lists render their empty
 *     states (Bookmarks, Prayer requests, Friend requests, Study sessions)
 */
const reject = (what) => async () => {
  throw new Error(`${what} is unavailable — no auth backend is configured for this build.`);
};

const entity = () => ({
  list: async () => [],
  filter: async () => [],
  get: async () => null,
  create: async () => ({}),
  update: async () => ({}),
  delete: async () => ({}),
});

export const db = {
  auth: {
    isAuthenticated: async () => false,
    me: async () => null,
    // awaitable credential flows → reject so forms show their error state
    loginViaEmailPassword: reject("Email sign-in"),
    register: reject("Registration"),
    verifyOtp: reject("OTP verification"),
    resendOtp: reject("OTP resend"),
    resetPasswordRequest: reject("Password reset request"),
    resetPassword: reject("Password reset"),
    // redirect / void flows → no-op
    loginWithProvider: () => {},
    redirectToLogin: () => {},
    logout: () => {},
    setToken: () => {},
  },
  entities: new Proxy({}, { get: () => entity() }),
  integrations: { Core: { UploadFile: async () => ({ file_url: "" }) } },
};

export const base44 = db;
export default db;
