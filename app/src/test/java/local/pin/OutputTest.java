package local.pin;

import static local.pin.Store.*;
import static org.junit.Assert.*;

import android.content.*;
import android.database.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import java.io.*;
import java.nio.file.Files;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowContentResolver;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class OutputTest {
  public static class Media extends ContentProvider {
    File file;
    ContentValues saved;
    boolean published, deleted;

    public boolean onCreate() {
      return true;
    }

    public String getType(Uri u) {
      return "image/png";
    }

    public Cursor query(Uri u, String[] p, String s, String[] a, String o) {
      return new MatrixCursor(p);
    }

    final java.util.List<String> names = new java.util.ArrayList<>();

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
      if (!"android:createDocument".equals(method)) return super.call(method, arg, extras);
      String name = extras.getString("_display_name");
      names.add(name);
      Uri dir = extras.getParcelable("uri");
      Bundle reply = new Bundle();
      reply.putParcelable(
          "uri",
          DocumentsContract.buildDocumentUriUsingTree(
              dir, DocumentsContract.getDocumentId(dir) + "/" + name));
      return reply;
    }

    public Uri insert(Uri u, ContentValues v) {
      saved = new ContentValues(v);
      published = false;
      deleted = false;
      return Uri.withAppendedPath(u, "42");
    }

    public int update(Uri u, ContentValues v, String w, String[] a) {
      published = v.getAsInteger("is_pending") == 0;
      return 1;
    }

    public int delete(Uri u, String w, String[] a) {
      deleted = true;
      return 1;
    }

    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
      return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode));
    }
  }

  @org.junit.After
  public void closeTestStore() {
    if (Store.db != null) {
      Store.db.close();
      Store.db = null;
    }
  }

  @Test
  public void publishesOnlyVerifiedBytes() throws Exception {
    Context c = RuntimeEnvironment.getApplication();
    init(c);
    Media media = Robolectric.buildContentProvider(Media.class).create("media").get();
    media.file = File.createTempFile("published", ".png", c.getCacheDir());
    ShadowContentResolver.registerProviderInternal("media", media);
    File input = File.createTempFile("original", ".png", c.getCacheDir());
    try (FileOutputStream out = new FileOutputStream(input)) {
      Bitmap bitmap = Bitmap.createBitmap(300, 240, Bitmap.Config.ARGB_8888);
      bitmap.eraseColor(Color.GREEN);
      assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out));
    }
    Fetch worker = Robolectric.buildService(Fetch.class).create().get();
    worker.cr = c.getContentResolver();
    assertEquals(300, BitmapFactory.decodeFile(input.getPath()).getWidth());
    String hash = Fetch.hash(new FileInputStream(input));
    for (String dest : new String[] {"A", "D"}) {
      String[] item = {"1", "12345", "", dest, "插画/线稿"};
      worker.save(item, input, "image/png", hash);
      assertEquals(1, (int) media.saved.getAsInteger("is_pending"));
      assertEquals(
          (dest.equals("A") ? "Pictures" : "Download") + "/Pinterest/插画/线稿/",
          media.saved.getAsString("relative_path"));
      assertTrue(media.published);
      assertArrayEquals(
          Files.readAllBytes(input.toPath()), Files.readAllBytes(media.file.toPath()));
      try {
        worker.save(item, input, "image/png", "000000000000");
        fail();
      } catch (Transfer.Failure expected) {
        assertTrue(media.deleted);
        assertFalse(media.published);
      }
    }
    Media tree = Robolectric.buildContentProvider(Media.class).create("test.saf").get();
    tree.file = File.createTempFile("saf", ".png", c.getCacheDir());
    ShadowContentResolver.registerProviderInternal("test.saf", tree);
    worker.save(
        new String[] {"1", "12345", "", "content://test.saf/tree/root", "插画/线稿"},
        input,
        "image/png",
        hash);
    assertEquals(
        java.util.Arrays.asList("插画", "线稿", "12345_" + hash.substring(0, 10) + ".png"), tree.names);
    assertArrayEquals(Files.readAllBytes(input.toPath()), Files.readAllBytes(tree.file.toPath()));
  }
}
