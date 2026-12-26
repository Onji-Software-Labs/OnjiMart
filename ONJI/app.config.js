// Private Android QA builds carry their own identity and require an explicit test API.
module.exports = ({ config }) => {
  if (process.env.ONJI_ANDROID_QA !== "1") return config;

  let url;
  try {
    url = new URL(process.env.ONJI_QA_API_ORIGIN || "");
  } catch {
    throw new Error("Set ONJI_QA_API_ORIGIN to the approved HTTPS test backend before building Android QA.");
  }
  if (url.protocol !== "https:" || url.username || url.password || url.pathname !== "/" ||
      url.search || url.hash || ["localhost", "127.0.0.1", "0.0.0.0", "[::1]"].includes(url.hostname)) {
    throw new Error("ONJI_QA_API_ORIGIN must be an HTTPS origin reachable from the Android device.");
  }

  return {
    ...config,
    name: "OnjiMart QA",
    scheme: "onji-qa",
    android: {
      ...config.android,
      package: config.android.package + ".qa",
    },
    updates: { ...config.updates, enabled: false },
    plugins: [...(config.plugins || []).map((plugin) =>
      Array.isArray(plugin) && plugin[0] === "expo-build-properties"
        ? [plugin[0], { ...plugin[1], android: { ...plugin[1]?.android, usesCleartextTraffic: false } }]
        : plugin
    ), ["expo-dev-client", { addGeneratedScheme: false }]],
    extra: {
      ...config.extra,
      androidQa: true,
      qaApiOrigin: url.origin,
    },
  };
};
