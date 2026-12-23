// @vitest-environment node
import { unstable_doesMiddlewareMatch } from "next/experimental/testing/server";
import { NextRequest } from "next/server";
import { describe, expect, it } from "vitest";
import { config, proxy } from "./proxy";

const matches = (url: string) => unstable_doesMiddlewareMatch({ config, nextConfig: {}, url });

describe("proxy", () => {
  it.each(["/", "/dashboard", "/roadmap", "/topics/x", "/session/1", "/goals", "/onboarding"])(
    "protege %s",
    (url) => expect(matches(url)).toBe(true),
  );

  it.each(["/login", "/login?error=google", "/api/me", "/_next/static/a.js", "/demo/markdown-editor"])(
    "não intercepta %s",
    (url) => expect(matches(url)).toBe(false),
  );

  it("sem cookie de sessão, redireciona para o login", () => {
    const response = proxy(new NextRequest("http://localhost:3000/dashboard"));
    expect(response.status).toBe(307);
    expect(response.headers.get("location")).toBe("http://localhost:3000/login");
  });

  it("com cookie de sessão, deixa passar", () => {
    const request = new NextRequest("http://localhost:3000/dashboard", {
      headers: { cookie: "AXIOM_SESSION=abc" },
    });
    expect(proxy(request).headers.get("location")).toBeNull();
  });
});
