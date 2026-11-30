import { Module } from '@nestjs/common';
import { AuthController, OfficersController } from './accounts.controller';
import { AccountsService } from './accounts.service';
import { DatabaseService } from './database.service';
import { HealthController } from './health.controller';

@Module({
  controllers: [HealthController, AuthController, OfficersController],
  providers: [AccountsService, DatabaseService],
})
export class AppModule {}
