type BrowserWindow = { location?: { hostname: string; origin: string } };

const LOOPBACK_HOSTS = ['localhost', '127.0.0.1', '[::1]'];

export function resolveApiBaseURL(
  hostWindow: BrowserWindow | undefined,
  configuredOrigin?: string,
): string | undefined {
  // React Native can define window without a browser location.
  const location = hostWindow?.location;
  return location && LOOPBACK_HOSTS.includes(location.hostname)
    ? location.origin
    : configuredOrigin || location?.origin;
}
