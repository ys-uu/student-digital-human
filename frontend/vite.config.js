/**
 * Vite 配置：开发代理 + 构建 + 文件监听防抖。
 *
 * 关于 watch 配置（重要）：
 *   本仓库放在 OneDrive 同步目录下，编辑器保存时会先写临时文件（如
 *   `.index.vue.<pid>.<uuid>.tmpdir/`）再原子替换，Vite 的 chokidar 会去 watch
 *   这个临时目录，Windows 上抛 EBUSY 直接把 dev server 干掉。
 *   下面的 ignored + awaitWriteFinish 是针对这个问题的处理；
 *   编辑器侧配合 `.vscode/settings.json` 的 `files.safeWrite: "off"`。
 */
import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath, URL } from 'node:url'

export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      // @ 映射到 src
      '@': fileURLToPath(new URL('./src', import.meta.url))
    }
  },
  // 开发环境走代理，不用写死 baseURL
  server: {
    watch: {
      // 忽略编辑器原子保存留下的临时目录/文件，避免 Windows 下 EBUSY 崩溃
      ignored: [
        '**/.*.tmpdir/**',
        '**/.*.tmp',
        '**/*.tmp',
        '**/node_modules/**',
        '**/.git/**'
      ],
      // 等文件写完再触发变更，规避「读到半截文件」和替换瞬间的句柄冲突
      awaitWriteFinish: {
        stabilityThreshold: 200,
        pollInterval: 50
      }
    },
    // 安全响应头：CSP 先以 Report-Only 模式观察，只在控制台报告违规、不拦截业务
    headers: {
      'Content-Security-Policy-Report-Only': [
        "default-src 'self'",
        // dev 模式先放行内联与 eval，观察期确认无依赖后再收紧
        "script-src 'self' 'unsafe-inline' 'unsafe-eval'",
        // Element Plus 运行时会注入内联样式，unsafe-inline 必须保留
        "style-src 'self' 'unsafe-inline'",
        "img-src 'self' data: blob:",
        "font-src 'self' data:",
        // Vite HMR 依赖 WebSocket，需要放行 ws:
        "connect-src 'self' ws:",
        "object-src 'none'",
        "base-uri 'self'"
      ].join('; '),
      // 本系统不使用摄像头、麦克风、定位，全部禁用
      'Permissions-Policy': 'camera=(), microphone=(), geolocation=()'
    },
    proxy: {
      // AI 流式对话必须先于 /api 匹配，转发到 Python ai-service（:8000），
      // 与生产环境 Nginx 的 location /api/v1/ai/ 规则保持一致（nginx.conf:88）。
      // 注意：这里必须显式关闭缓冲/压缩，否则 SSE 会被攒成一整块再返回。
      '/api/v1/ai': {
        target: 'http://localhost:8000',
        changeOrigin: true
      },
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true
      },
      '/qr': {
        target: 'http://localhost:8080',
        changeOrigin: true
      },
      '/ws': {
        target: 'ws://localhost:8080',
        ws: true,
        changeOrigin: true
      }
    }
  }
})