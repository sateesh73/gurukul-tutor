FROM alpine:3.21

RUN apk add --no-cache \
    nodejs \
    python3 \
    g++ \
    openjdk21-jdk \
    && addgroup -g 1001 -S sandbox \
    && adduser -u 1001 -S sandbox -G sandbox

WORKDIR /app
COPY server.js /app/server.js

USER sandbox
EXPOSE 2358

CMD ["node", "/app/server.js"]
