FROM node:26-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .
RUN npm run build

# Runs without root and listens on 8080.
FROM nginxinc/nginx-unprivileged:1.31-alpine
COPY nginx.conf.template /etc/nginx/templates/default.conf.template
COPY --from=build /app/dist /usr/share/nginx/html
ENV BACKEND=backend:8081
HEALTHCHECK --interval=10s --timeout=3s --start-period=5s CMD wget -qO /dev/null http://127.0.0.1:8080/robots.txt || exit 1
