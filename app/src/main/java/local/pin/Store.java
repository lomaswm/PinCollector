package local.pin;

import android.content.*;
import android.database.*;
import android.database.sqlite.*;
import java.util.*;

class Store {
  static SQLiteDatabase db;

  static synchronized void init(Context c) {
    if (db != null) return;
    db = c.openOrCreateDatabase("local.db", 0, null);
    sql(
        "CREATE TABLE IF NOT EXISTS board(id TEXT PRIMARY KEY,name TEXT,cover TEXT,total"
            + " INTEGER,sel INTEGER DEFAULT 0)");
    sql(
        "CREATE TABLE IF NOT EXISTS pic(b TEXT,p TEXT,url TEXT,thumb TEXT,section TEXT,sel INTEGER"
            + " DEFAULT 1,PRIMARY KEY(b,p))");
    sql(
        "CREATE TABLE IF NOT EXISTS job(id INTEGER PRIMARY KEY,b TEXT,p TEXT,url TEXT,dest"
            + " TEXT,folder TEXT,state INTEGER DEFAULT 0,error TEXT DEFAULT '',hash TEXT,uri"
            + " TEXT,parent TEXT, UNIQUE(b,p,dest,folder))");
    sql("CREATE INDEX IF NOT EXISTS st ON job(state)");
    sql("CREATE INDEX IF NOT EXISTS digest ON job(hash)");
  }

  static void sql(String q, Object... args) {
    db.execSQL(q, args);
  }

  static ArrayList<String[]> rows(String q, String... args) {
    ArrayList<String[]> out = new ArrayList<>();
    try (Cursor c = db.rawQuery(q, args)) {
      while (c.moveToNext()) {
        String[] a = new String[c.getColumnCount()];
        for (int i = 0; i < a.length; i++) a[i] = c.isNull(i) ? "" : c.getString(i);
        out.add(a);
      }
    }
    return out;
  }

  static String one(String q, String... args) {
    ArrayList<String[]> r = rows(q, args);
    return r.size() == 0 ? "" : r.get(0)[0];
  }

  static void board(String id, String name, String cover, int count) {
    sql("INSERT OR IGNORE INTO board(id,name,cover,total) VALUES(?,?,?,?)", id, name, cover, count);
    sql(
        "UPDATE board SET name=?,cover=CASE WHEN ?='' THEN cover ELSE ? END,total=CASE WHEN ?<0"
            + " THEN total ELSE ? END WHERE id=?",
        name,
        cover,
        cover,
        count,
        count,
        id);
  }

  static void pic(String b, String p, String url, String thumb, String section) {
    if (!Net.valid(url)) return;
    sql(
        "INSERT OR IGNORE INTO pic(b,p,url,thumb,section) VALUES(?,?,?,?,?)",
        b,
        p,
        url,
        thumb,
        section);
    sql(
        "UPDATE pic SET url=?,thumb=?,section=CASE WHEN ?='' THEN section ELSE ? END WHERE b=? AND"
            + " p=?",
        url,
        thumb,
        section,
        section,
        b,
        p);
    sql("UPDATE board SET cover=? WHERE id=? AND cover=''", thumb, b);
  }

  static int enqueue(String dest) {
    int n = 0;
    db.beginTransaction();
    try {
      for (String[] a :
          rows(
              "SELECT b,p,url,name,section FROM pic JOIN board ON board.id=b WHERE board.sel=1 AND"
                  + " pic.sel=1")) {
        String folder = Net.clean(a[3]) + (a[4].isEmpty() ? "" : "/" + Net.clean(a[4]));
        sql(
            "INSERT OR IGNORE INTO job(b,p,url,dest,folder) VALUES(?,?,?,?,?)",
            a[0],
            a[1],
            a[2],
            dest,
            folder);
        sql(
            "UPDATE job SET url=?,state=0,error='' WHERE b=? AND p=? AND dest=? AND folder=? AND"
                + " state IN (0,2,3)",
            a[2],
            a[0],
            a[1],
            dest,
            folder);
        n += Integer.parseInt(one("SELECT changes()"));
      }
      db.setTransactionSuccessful();
    } finally {
      db.endTransaction();
    }
    return n;
  }
}
