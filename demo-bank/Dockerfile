FROM node:22-alpine
WORKDIR /app
COPY server.mjs ./
COPY public ./public
ENV NODE_ENV=production PORT=4300
USER node
EXPOSE 4300
HEALTHCHECK --interval=30s --timeout=3s CMD wget -qO- http://127.0.0.1:4300/healthz || exit 1
CMD ["node", "server.mjs"]
