FROM node:22-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
ARG VITE_GOOGLE_CLIENT_ID
ENV VITE_GOOGLE_CLIENT_ID=$VITE_GOOGLE_CLIENT_ID
# FR-AI-05: URL file mô hình chấm phát âm; để trống thì dùng /models/pronunciation/ của chính web
ARG VITE_PRONUNCIATION_MODEL_URL
ARG VITE_PRONUNCIATION_VOCAB_URL
ENV VITE_PRONUNCIATION_MODEL_URL=$VITE_PRONUNCIATION_MODEL_URL
ENV VITE_PRONUNCIATION_VOCAB_URL=$VITE_PRONUNCIATION_VOCAB_URL
RUN npm run build

FROM nginx:1.30-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80
