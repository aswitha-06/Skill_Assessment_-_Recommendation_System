// Shared backend URL for student and admin pages.
// Replace the production URL after deploying your backend.
const LOCAL_API_URL = "http://localhost:8080";
const PRODUCTION_API_URL = "https://YOUR-BACKEND.onrender.com";

const isLocalDevelopment =
    window.location.hostname === "localhost" ||
    window.location.hostname === "127.0.0.1";

const BASE_URL = isLocalDevelopment
    ? LOCAL_API_URL
    : PRODUCTION_API_URL;
