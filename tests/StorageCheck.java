package local.pin;

import static local.pin.Store.*;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import java.io.*;

// Only on a disposable emulator. Uses test-only rows, deletes its published test images.
public class StorageCheck extends Instrumentation {
  public void onCreate(Bundle b) {
    super.onCreate(b);
    start();
  }

  public void onStart() {
    Bundle report = new Bundle();
    Context c = getTargetContext();
    String id = "test" + System.nanoTime();
    try {
      init(c);
      Fetch worker = new Fetch();
      worker.cr = c.getContentResolver();
      File f = new File(c.getCacheDir(), "check.png");
      Bitmap bm = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
      bm.eraseColor(Color.BLUE);
      try (OutputStream o = new FileOutputStream(f)) {
        bm.compress(Bitmap.CompressFormat.PNG, 100, o);
      }
      String hash = Fetch.hash(new FileInputStream(f));
      if (!"image/png".equals(worker.validate(f))) throw new AssertionError();
      board(id, "验收", "", "".length());
      sql("UPDATE board SET sel=1 WHERE id=?", id);
      pic(id, "1", "https://i.pinimg.com/test", "", "分区");
      for (String d : new String[] {"A", "D"}) {
        enqueue(d);
        String[] row =
            rows("SELECT id,p,url,dest,folder FROM job WHERE b=? AND dest=?", id, d).get(0);
        if (!"验收/分区".equals(row[4])) throw new AssertionError();
        worker.save(row, f, "image/png", hash);
        Uri u = Uri.parse(one("SELECT uri FROM job WHERE id=?", row[0]));
        try {
          if (!hash.equals(Fetch.hash(worker.cr.openInputStream(u)))) throw new AssertionError();
          enqueue(d);
          if (!one("SELECT state FROM job WHERE id=?", row[0]).equals("1"))
            throw new AssertionError();
          report.putString(d, "PASS " + u);
        } finally {
          worker.cr.delete(u, null, null);
        }
      }
      f.delete();
      report.putString("result", "PASS");
    } catch (Throwable e) {
      report.putString("error", android.util.Log.getStackTraceString(e));
    } finally {
      sql("DELETE FROM job WHERE b=?", id);
      sql("DELETE FROM pic WHERE b=?", id);
      sql("DELETE FROM board WHERE id=?", id);
      finish(report.containsKey("error") ? 1 : -1, report);
    }
  }
}
