import { Body, Controller, Delete, ForbiddenException, Get, Header, Headers, HttpCode, Param, Patch, Post, Req } from '@nestjs/common';
import { AccountsService } from './accounts.service';

@Controller('auth')
export class AuthController {
  constructor(private readonly accounts: AccountsService) {}

  @Post('sign-in')
  @HttpCode(200)
  @Header('Cache-Control', 'no-store')
  signIn(
    @Body() body: { username?: unknown; password?: unknown },
    @Req() req: { headers?: Record<string, string | string[] | undefined>; ip?: string },
  ) {
    const forwarded = req?.headers?.['x-forwarded-for'];
    const rawIp = Array.isArray(forwarded) ? forwarded[0] : forwarded?.split(',')[0];
    return this.accounts.signIn(body, rawIp || req?.ip);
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

  @Post('change-password')
  @HttpCode(204)
  changePassword(
    @Headers('authorization') authorization: string | undefined,
    @Body() body: { currentPassword?: unknown; newPassword?: unknown },
  ) {
    return this.accounts.changePassword(authorization, body);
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

  @Post('routes')
  @Header('Cache-Control', 'no-store')
  async createRoute(
    @Headers('authorization') authorization: string | undefined,
    @Body() body: { name?: unknown },
  ) {
    await this.requireAdmin(authorization);
    return this.accounts.createRoute(body);
  }

  @Delete('routes/:id')
  @HttpCode(204)
  async deleteRoute(
    @Headers('authorization') authorization: string | undefined,
    @Param('id') id: string,
  ) {
    await this.requireAdmin(authorization);
    return this.accounts.deleteRoute(id);
  }

  @Patch(':id/route')
  @Header('Cache-Control', 'no-store')
  async updateRoute(
    @Headers('authorization') authorization: string | undefined,
    @Param('id') id: string,
    @Body() body: { routeId?: unknown },
  ) {
    await this.requireAdmin(authorization);
    return this.accounts.updateOfficerRoute(id, body);
  }

  @Delete(':id')
  @HttpCode(204)
  async removeOfficer(
    @Headers('authorization') authorization: string | undefined,
    @Param('id') id: string,
  ) {
    await this.requireAdmin(authorization);
    return this.accounts.deleteOfficer(id);
  }

  private async requireAdmin(authorization?: string) {
    const account = await this.accounts.currentAccount(authorization);
    if (account.role !== 'admin') throw new ForbiddenException('Admin access required.');
  }
}
