import { mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { digest, newToken } from './service.mjs';

const applicationData = process.env.LOCALAPPDATA;
if (!applicationData) throw new Error('Run this on the Windows pilot owner’s computer.');
const ownerDirectory = join(applicationData, 'MzFit', 'TrainerSync', 'Hosted');
mkdirSync(ownerDirectory, { recursive: true });
const codesPath = join(ownerDirectory, 'trainer-credentials.json');
const slots = ['owner-test', 'trainer-1', 'trainer-2'];
try {
  const credentials = Object.fromEntries(slots.map(slot => [slot, newToken()]));
  writeFileSync(codesPath, JSON.stringify(credentials, null, 2), { flag: 'wx' });
} catch (error) {
  if (error.code !== 'EEXIST') throw error;
}
const credentials = JSON.parse(readFileSync(codesPath, 'utf8'));
if (slots.some(slot => !/^[\w-]{43}$/.test(credentials[slot]))) {
  throw new Error('The local trainer credentials could not be read.');
}
const config = JSON.parse(readFileSync(new URL('./wrangler.jsonc', import.meta.url), 'utf8'));
config.main = '../worker.mjs';
config.vars = { TRAINER_ACCOUNTS: Object.fromEntries(slots.map(slot => [digest(credentials[slot]), slot])) };
const build = fileURLToPath(new URL('./build/', import.meta.url));
mkdirSync(build, { recursive: true });
writeFileSync(join(build, 'hosted.wrangler.json'), JSON.stringify(config, null, 2));
console.log('Prepared Cloudflare configuration and three separate trainer credentials.');
