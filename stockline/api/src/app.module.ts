import { Module } from '@nestjs/common';
import { AuthController, OfficersController } from './accounts.controller';
import { AccountsService } from './accounts.service';
import { DatabaseService } from './database.service';
import { HealthController } from './health.controller';
import { StockController } from './stock.controller';
import { CatalogImportController } from './catalog-import.controller';
import { CustomersController } from './customers.controller';
import { SalesController } from './sales.controller';
import { SalesService } from './sales.service';
import { MobileSyncController } from './mobile-sync.controller';

@Module({
  controllers: [HealthController, AuthController, OfficersController, StockController, CatalogImportController, CustomersController, SalesController, MobileSyncController],
  providers: [AccountsService, DatabaseService, SalesService],
})
export class AppModule {}
