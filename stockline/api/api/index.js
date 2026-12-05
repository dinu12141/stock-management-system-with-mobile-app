require('reflect-metadata');
const { NestFactory } = require('@nestjs/core');
const { AppModule } = require('../dist/app.module');
const { DatabaseService } = require('../dist/database.service');

let cachedHandler;

async function createHandler() {
  const app = await NestFactory.create(AppModule, { logger: ['error', 'warn'] });
  app.setGlobalPrefix('v1');
  await app.get(DatabaseService).initialize();
  await app.init();
  return app.getHttpAdapter().getInstance();
}

module.exports = async function handler(req, res) {
  if (!cachedHandler) {
    cachedHandler = createHandler().catch((err) => {
      cachedHandler = undefined;
      throw err;
    });
  }
  const expressApp = await cachedHandler;
  return expressApp(req, res);
};
