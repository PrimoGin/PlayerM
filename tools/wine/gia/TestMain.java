package app.playerm.core;
/** Chỉ để thử: trỏ PikPak và SubtitleCat sang máy chủ giả rồi mở PlayerM như thường. */
public class TestMain { public static void main(String[] a) throws Exception {
  String h="http://127.0.0.1:8097"; PikPakApi.DRIVE_HOST=h; PikPakApi.USER_HOST=h; SubCat.host=h;
  var s=app.playerm.data.PikPakStore.INSTANCE; s.put("access_token","at"); s.put("refresh_token","rt"); s.put("expiry",""+(System.currentTimeMillis()+9_000_000L)); s.put("captcha_token","c"); s.put("captcha_expiry",""+(System.currentTimeMillis()+9_000_000L)); s.put("username","thu"); s.put("user_id","u");
  app.playerm.MainKt.main(a); } }
