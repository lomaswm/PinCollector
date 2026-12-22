package local.pin;

import static local.pin.Store.*;

import android.net.Uri;
import java.util.Locale;

/** Local collections never become Pinterest boards or navigation targets. */
final class Saves {
  static final String ALL = "个人收藏", LOOSE = "未整理";

  static boolean local(String id) {
    return id.startsWith("saves:");
  }

  static String profile(String url) {
    Uri u = Uri.parse(url);
    if (!"https".equals(u.getScheme()) || !"www.pinterest.com".equals(u.getEncodedAuthority()))
      return "";
    java.util.List<String> p = u.getPathSegments();
    if (p.isEmpty()) return "";
    String owner = p.get(0).toLowerCase(Locale.ROOT);
    if (!owner.matches("[a-z0-9_][a-z0-9_.-]{0,79}")
        || owner.matches(
            "pin|pins|ideas|search|login|logout|signup|challenge|captcha|explore|settings|business|shopping|today|home|homefeed|videos|watch|following|notifications|messages|help|topics|create|pin-builder|_saved|_pins"))
      return "";
    if (p.size() > 1
        && p.get(1).matches("_created|_following|_followers|_shop|_community|_activity")) return "";
    return owner;
  }

  static boolean landing(String url) {
    if (profile(url).isEmpty()) return false;
    java.util.List<String> p = Uri.parse(url).getPathSegments();
    return p.size() == 1
        || p.get(1).matches("_saved|_pins|_all_pins|_unorganized|_quick_saves|_profile");
  }

  static String key(String owner, boolean loose) {
    return "saves:" + owner + (loose ? ":loose" : ":all");
  }

  static void put(String id, String pin, String url, String thumb) {
    if (!Net.valid(url) || !pin.matches("[0-9]+")) return;
    String name = id.endsWith(":loose") ? LOOSE : ALL;
    sql("INSERT OR IGNORE INTO board(id,name,cover,total) VALUES(?,?,?,-1)", id, name, thumb);
    pic(id, pin, url, thumb, "");
  }

  static void preview(String id, java.util.Set<String> seen) {
    if (seen.isEmpty()) return;
    db.beginTransaction();
    try {
      sql("UPDATE board SET sel=CASE WHEN id=? THEN 1 ELSE 0 END", id);
      sql("UPDATE pic SET sel=0 WHERE b=?", id);
      for (String p : seen) sql("UPDATE pic SET sel=1 WHERE b=? AND p=?", id, p);
      db.setTransactionSuccessful();
    } finally {
      db.endTransaction();
    }
  }
}
