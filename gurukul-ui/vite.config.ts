import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    port: 3000,
    proxy: {
      '/realms': 'http://localhost:8081',
      '/api/v1/auth': 'http://localhost:8040',
      '/api/v1/users': 'http://localhost:8040',
      '/api/v1/companies': 'http://localhost:8040',
      '/api/v1/courses': 'http://localhost:8041',
      '/api/v1/progress': 'http://localhost:8041',
      '/media': 'http://localhost:8041',
      '/api/v1/products': 'http://localhost:8042',
      '/api/v1/subscriptions': 'http://localhost:8042',
      '/api/v1/quizzes': 'http://localhost:8043',
    },
  },
})
