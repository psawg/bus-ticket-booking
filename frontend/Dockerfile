# Giai đoạn 1: build các trang tĩnh bằng Vite
FROM node:22-alpine AS build
WORKDIR /app

COPY package.json package-lock.json ./
RUN npm ci

COPY . .
# Địa chỉ backend mà TRÌNH DUYỆT gọi tới (nhúng vào JS lúc build)
ARG VITE_API_URL=http://localhost:8080
ENV VITE_API_URL=$VITE_API_URL
RUN npm run build

# Giai đoạn 2: phục vụ thư mục dist bằng Nginx
FROM nginx:1.27-alpine
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80
