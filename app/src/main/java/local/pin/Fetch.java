package local.pin;

import static android.provider.DocumentsContract.*;
import static local.pin.Store.*;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.*;
import java.io.*;
import java.net.*;
import java.security.*;
import java.util.*;
import local.pin.Transfer.Failure;
import local.pin.Transfer.Limit;

public class Fetch extends Service {
  static volatile boolean active, paused;
  static volatile String info = "";
  static volatile int percent = -1;
  static final String CHANNEL = "downloads";

  ContentResolver cr;
  int last;

  @Override
  public IBinder onBind(Intent i) {
    return null;
  }

  Notification notice(String s) {
    return new Notification.Builder(this, CHANNEL)
        .setContentTitle("Pin Collector")
        .setContentText(s)
        .setSmallIcon(android.R.drawable.stat_sys_download)
        .setContentIntent(
            PendingIntent.getActivity(
                this, 1, new Intent(this, Main.class), PendingIntent.FLAG_IMMUTABLE))
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .build();
  }

  @Override
  public int onStartCommand(Intent intent, int flags, int start) {
    Store.init(this);
    cr = getContentResolver();
    getSystemService(NotificationManager.class)
        .createNotificationChannel(
            new NotificationChannel(CHANNEL, "图片下载", NotificationManager.IMPORTANCE_LOW));
    startForeground(2, notice("正在准备图片"));
    last = start;
    paused = false;
    if (!active) {
      active = true;
      new Thread(this::work).start();
    }
    return START_NOT_STICKY;
  }

  @Override
  public void onTimeout(int id, int type) {
    paused = true;
    stopSelf();
  }

  void work() {
    try {
      while (!paused) {
        ArrayList<String[]> q =
            rows("SELECT id,p,url,dest,folder FROM job WHERE state=0 ORDER BY id LIMIT 1");
        if (q.isEmpty()) break;
        String[] r = q.get(0);
        info = r[4] + "  ·  " + r[1];
        percent = -1;
        getSystemService(NotificationManager.class).notify(2, notice(info));
        File f = new File(getFilesDir(), r[0] + ".part");
        try {
          transfer(r[2], f);
          if (paused) break;
          String mime = validate(f), hash = hash(new FileInputStream(f));
          String existing =
              one(
                  "SELECT uri FROM job WHERE state=1 AND hash=? AND dest=? AND folder=? LIMIT 1",
                  hash,
                  r[3],
                  r[4]);
          if (paused) break;
          if (!existing.isEmpty() && exists(existing)) {
            sql("UPDATE job SET state=4,hash=?,uri=? WHERE id=?", hash, existing, r[0]);
          } else {
            save(r, f, mime, hash);
          }
          f.delete();
        } catch (Exception e) {
          if (paused) break;
          sql(
              "UPDATE job SET state=2,error=? WHERE id=? AND state=0",
              e instanceof Failure
                  ? e.getMessage()
                  : e.getClass().getSimpleName() + " · 请检查网络、空间和目录权限",
              r[0]);
          if (e instanceof Limit) {
            paused = true;
            break;
          }
        }
        Thread.sleep(350);
      }
    } catch (Exception e) {
      paused = true;
    } finally {
      new Handler(getMainLooper())
          .post(
              () -> {
                active = false;
                info = "";
                percent = -1;
                if (!paused && !one("SELECT id FROM job WHERE state=0 LIMIT 1").isEmpty()) {
                  active = true;
                  new Thread(this::work).start();
                } else {
                  stopForeground(STOP_FOREGROUND_REMOVE);
                  stopSelf(last);
                }
              });
    }
  }

  boolean exists(String s) {
    try (InputStream in = cr.openInputStream(Uri.parse(s))) {
      return in != null && in.read() != -1;
    } catch (Exception e) {
      return false;
    }
  }

  void transfer(String url, File f) throws Exception {
    SharedPreferences meta = getSharedPreferences("parts", 0);
    String key = f.getName();
    Transfer.transfer(
        url,
        f,
        meta.getString(key, ""),
        tag -> {
          if (tag.isEmpty()) meta.edit().remove(key).commit();
          else meta.edit().putString(key, tag).commit();
        },
        () -> paused,
        v -> percent = v);
  }

  String validate(File f) throws Exception {
    BitmapFactory.Options o = new BitmapFactory.Options();
    o.inJustDecodeBounds = true;
    BitmapFactory.decodeFile(f.getPath(), o);
    if (o.outWidth <= 0 || o.outHeight <= 0 || o.outMimeType == null) throw new Failure("无法识别图片");
    Bitmap decoded =
        ImageDecoder.decodeBitmap(
            ImageDecoder.createSource(f),
            (decoder, info, src) -> {
              decoder.setTargetSampleSize(Math.max(1, Math.max(o.outHeight, o.outWidth) / 1024));
              decoder.setOnPartialImageListener(error -> false);
            });
    decoded.recycle();
    return o.outMimeType;
  }

  static String hash(InputStream input) throws Exception {
    MessageDigest md = MessageDigest.getInstance("SHA-256");
    try (InputStream in = input) {
      byte[] b = new byte[65536];
      int n;
      while ((n = in.read(b)) != -1) md.update(b, 0, n);
    }
    StringBuilder h = new StringBuilder();
    for (byte x : md.digest()) h.append(String.format(Locale.US, "%02x", x & 255));
    return h.toString();
  }

  Uri folder(Uri tree, String path) throws Exception {
    Uri dir = buildDocumentUriUsingTree(tree, getTreeDocumentId(tree));
    for (String name : path.split("/")) {
      Uri kids = buildChildDocumentsUriUsingTree(tree, getDocumentId(dir));
      Uri found = null;
      try (Cursor c =
          cr.query(
              kids,
              new String[] {
                Document.COLUMN_DISPLAY_NAME, Document.COLUMN_DOCUMENT_ID, Document.COLUMN_MIME_TYPE
              },
              null,
              null,
              null)) {
        while (c.moveToNext())
          if (name.equals(c.getString(0)) && Document.MIME_TYPE_DIR.equals(c.getString(2))) {
            found = buildDocumentUriUsingTree(tree, c.getString(1));
            break;
          }
      }
      dir = found != null ? found : createDocument(cr, dir, Document.MIME_TYPE_DIR, name);
      if (dir == null) throw new Failure("无法建立分区目录");
    }
    return dir;
  }

  void save(String[] r, File f, String mime, String digest) throws Exception {
    // Known image types also work when the vendor MIME registry is incomplete.
    String ext = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mime);
    if ("image/jpeg".equals(mime)) ext = "jpg";
    if ("image/png".equals(mime)) ext = "png";
    if ("image/webp".equals(mime)) ext = "webp";
    if ("image/gif".equals(mime)) ext = "gif";
    if ("image/avif".equals(mime)) ext = "avif";
    if (ext == null) throw new Failure("不支持该图片格式");
    String name = Net.clean(r[1]) + "_" + digest.substring(0, 10) + "." + ext;
    boolean album = r[3].equals("A"), custom = r[3].startsWith("content:");
    Uri target, parent;
    if (custom) {
      parent = folder(Uri.parse(r[3]), r[4]);
      target = createDocument(cr, parent, mime, name);
    } else {
      String path = (album ? "Pictures" : "Download") + "/Pinterest/" + r[4];
      parent = buildDocumentUri("com.android.externalstorage.documents", "primary:" + path);
      ContentValues v = new ContentValues();
      v.put("_display_name", name);
      v.put("mime_type", mime);
      v.put("relative_path", path + "/");
      v.put("is_pending", 1);
      target =
          cr.insert(
              album
                  ? MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                  : MediaStore.Downloads.EXTERNAL_CONTENT_URI,
              v);
    }
    if (target == null) throw new Failure("创建文件失败");
    try {
      try (InputStream in = new FileInputStream(f);
          OutputStream out = cr.openOutputStream(target, "w")) {
        byte[] b = new byte[65536];
        int n;
        while ((n = in.read(b)) != -1) out.write(b, 0, n);
      }
      if (!digest.equals(hash(cr.openInputStream(target)))) throw new Failure("写入校验失败");
      if (!custom) {
        ContentValues v = new ContentValues();
        v.put("is_pending", 0);
        if (cr.update(target, v, null, null) != 1) throw new Failure("发布图片失败");
      }
      sql(
          "UPDATE job SET state=1,uri=?,parent=?,hash=? WHERE id=?",
          target.toString(),
          parent.toString(),
          digest,
          r[0]);
    } catch (Exception e) {
      if (custom) deleteDocument(cr, target);
      else cr.delete(target, null, null);
      throw e;
    }
  }
}
