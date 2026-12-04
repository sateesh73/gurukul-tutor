import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    port: 3000,
    proxy: {
      '/realms': 'http://localhost:8081',
      '/api/v1': 'http://localhost:8080',
      '/media': 'http://localhost:8080',
    },
  },
})
