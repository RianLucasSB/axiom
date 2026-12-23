import { defineConfig } from "vitest/config";

export default defineConfig({
  resolve: { tsconfigPaths: true },
  test: {
    environment: "jsdom",
    include: ["{app,components}/**/*.test.{ts,tsx}", "proxy.test.ts"],
  },
});
