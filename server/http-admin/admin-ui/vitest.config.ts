import { defineConfig, mergeConfig } from 'vitest/config';
import viteConfig from './vite.config.ts';

// Tests of the panel: React components in jsdom against a fake admin API (src/test/fakeApi.ts).
// "npm test" runs them once; Maven runs them in the test phase (skipped with -DskipUi or -DskipTests).
export default mergeConfig(
  viteConfig,
  defineConfig({
    test: {
      environment: 'jsdom',
      setupFiles: ['src/test/setup.ts'],
      include: ['src/**/*.test.{ts,tsx}'],
      restoreMocks: true,
    },
  }),
);
