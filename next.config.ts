import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  /* config options here */
  async rewrites() {
    const apiBaseUrl = process.env.PROJECTS_API_BASE_URL?.replace(/\/$/, "");
    if (!apiBaseUrl) return [];

    const proxiedPaths = ["/api/auth/csrf", "/api/auth/login", "/api/auth/logout", "/api/admin/me"];

    return proxiedPaths.map((path) => ({
      source: path,
      destination: `${apiBaseUrl}${path}`,
    }));
  },
  cacheComponents: true,
  partialPrefetching: true,
  logging: {
    fetches: {
      fullUrl: true,
    },
  },
  allowedDevOrigins: ["127.0.0.1"],
  turbopack: {
    rules: {
      "*.css": {
        loaders: ["@tailwindcss/turbopack"],
        as: "*.css",
      },
    },
  },
};

export default nextConfig;
