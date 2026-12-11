import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

// 開発時は api（apps/api、既定 :18080）へプロキシして同一オリジンにする。
// 本番（Cloudflare Pages）では VITE_API_BASE_URL に api の URL を入れてビルドする（api 側は CORS を許可）。
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      "/travel-requests": "http://localhost:18080",
    },
  },
});
