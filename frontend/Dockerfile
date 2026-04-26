# Базовый образ
FROM node:20-alpine AS builder

# Устанавливаем рабочую директорию
WORKDIR /app

# Копируем package.json и package-lock.json (или yarn.lock)
COPY package*.json ./

# Устанавливаем зависимости
RUN npm install

# Копируем весь исходный код
COPY . .

# Собираем проект
RUN npm run build

# ------------------------
# Production stage
FROM nginx:alpine

# Копируем билд в nginx
COPY --from=builder /app/dist /usr/share/nginx/html

# Копируем собственный конфиг nginx, если нужно (опционально)
# COPY nginx.conf /etc/nginx/conf.d/default.conf

# Экспонируем порт
EXPOSE 80

# Запуск nginx
CMD ["nginx", "-g", "daemon off;"]
