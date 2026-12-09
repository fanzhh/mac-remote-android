// GlassPort 官网单点配置 —— 开通收款与上传 APK 后只需修改这里
window.GLASSPORT_CONFIG = {
  version: "0.1.0",
  apkSize: "5.4 MB",
  minAndroid: "Android 8.0+",
  // 官方正式签名 Release APK 直链（随站点托管在 Cloudflare Pages 全球 CDN）：
  apkUrl: "downloads/glassport-0.1.0.apk?b=7",
  // 开通面包多 / 爱发电后填入国内购买页链接（留空则弹出邮件/发码指引）：
  buyCnUrl: "",
  // 开通 Lemon Squeezy / Paddle 后填入海外购买页链接（留空则弹出邮件指引）：
  buyGlobalUrl: "",
  priceCnEarly: "¥29",
  priceCnRegular: "¥49",
  priceGlobalEarly: "$6.99",
  priceGlobalRegular: "$9.99",
  supportEmail: "fanzhh@gmail.com",
};
