import { Body, Controller, ForbiddenException, Get, Header, Headers, HttpCode, Post } from '@nestjs/common';
import { AccountsService } from './accounts.service';

@Controller('auth')
export class AuthController {
  constructor(private readonly accounts: AccountsService) {}

  @Post('sign-in')
  @HttpCode(200)
  @Header('Cache-Control', 'no-store')
  signIn(@Body() body: { username?: unknown; password?: unknown }) {
    return this.accounts.signIn(body);
  }

  @Get('me')
  @Header('Cache-Control', 'no-store')
  me(@Headers('authorization') authorization?: string) {
    return this.accounts.currentAccount(authorization);
  }

  @Post('sign-out')
  @HttpCode(204)
  signOut(@Headers('authorization') authorization?: string) {
    return this.accounts.signOut(authorization);
  }

  @Post('officer-setup')
  @HttpCode(204)
  completeSetup(@Body() body: { token?: unknown; password?: unknown }) {
    return this.accounts.completeSetup(body);
  }
}

@Controller('officers')
export class OfficersController {
  constructor(private readonly accounts: AccountsService) {}

  @Get()
  @Header('Cache-Control', 'no-store')
  async list(@Headers('authorization') authorization?: string) {
    await this.requireAdmin(authorization);
    return this.accounts.listOfficers();
  }

  @Post()
  async create(
    @Headers('authorization') authorization: string | undefined,
    @Body() body: { displayName?: unknown; username?: unknown; password?: unknown },
  ) {
    await this.requireAdmin(authorization);
    return this.accounts.createOfficer(body);
  }

  @Get('setup-options')
  @Header('Cache-Control', 'no-store')
  async setupOptions(@Headers('authorization') authorization?: string) {
    await this.requireAdmin(authorization);
    return this.accounts.setupOptions();
  }

  @Post('invitations')
  @Header('Cache-Control', 'no-store')
  async invite(
    @Headers('authorization') authorization: string | undefined,
    @Body() body: Parameters<AccountsService['inviteOfficer']>[0],
  ) {
    await this.requireAdmin(authorization);
    return this.accounts.inviteOfficer(body);
  }

  private async requireAdmin(authorization?: string) {
    const account = await this.accounts.currentAccount(authorization);
    if (account.role !== 'admin') throw new ForbiddenException('Admin access required.');
  }
}
