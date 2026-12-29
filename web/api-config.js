const LOCAL_API_URL = "http://localhost:8080";

const PRODUCTION_API_URL =
    "https://skill-assessment-backend-cwds.onrender.com";

const BASE_URL =
    window.location.hostname === "localhost" ||
    window.location.hostname === "127.0.0.1"
        ? LOCAL_API_URL
        : PRODUCTION_API_URL;