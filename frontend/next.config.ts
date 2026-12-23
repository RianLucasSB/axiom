import type { NextConfig } from "next";

// Destino do proxy /api/* em desenvolvimento. O backend (Spring Boot, AXI-5)
// roda por padrão em http://localhost:8080. Sobrescreva com BACKEND_URL.
const backendUrl = process.env.BACKEND_URL ?? "http://localhost:8080";

const nextConfig: NextConfig = {
  cacheComponents: true,
  partialPrefetching: true,
  // No canto padrão (inferior esquerdo), o indicador cobre o botão "Sair" do menu.
  devIndicators: { position: "bottom-right" },
  async rewrites() {
    return [
      {
        source: "/api/:path*",
        destination: `${backendUrl}/api/:path*`,
      },
    ];
  },
};

export default nextConfig;
