import 'reflect-metadata';
import type { IncomingMessage, ServerResponse } from 'node:http';
import { NestFactory } from '@nestjs/core';
import { AppModule } from '../src/app.module';
import { DatabaseService } from '../src/database.service';

type RequestHandler = (req: IncomingMessage, res: ServerResponse) => void;
let cachedHandler: Promise<RequestHandler> | undefined;

async function createHandler(): Promise<RequestHandler> {
  const app = await NestFactory.create(AppModule, { logger: ['error', 'warn'] });
  app.setGlobalPrefix('v1');
  await app.get(DatabaseService).initialize();
  await app.init();
  return app.getHttpAdapter().getInstance() as RequestHandler;
}

export default async function handler(req: IncomingMessage, res: ServerResponse) {
  if (!cachedHandler) {
    cachedHandler = createHandler().catch((err) => {
      cachedHandler = undefined;
      throw err;
    });
  }
  const expressApp = await cachedHandler;
  return expressApp(req, res);
}
