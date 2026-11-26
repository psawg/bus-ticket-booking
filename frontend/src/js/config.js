// Địa chỉ backend Spring Boot; đổi bằng biến môi trường VITE_API_URL (file .env) khi triển khai
export const API_URL = import.meta.env?.VITE_API_URL || 'http://localhost:8080';
