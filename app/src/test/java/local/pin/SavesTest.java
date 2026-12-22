package local.pin;

import static local.pin.Store.*;
import static org.junit.Assert.*;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class SavesTest {
  @org.junit.After
  public void closeTestStore() {
    if (Store.db != null) {
      Store.db.close();
      Store.db = null;
    }
  }

  @Test
  public void savesWithoutABoard() {
    String root = "https://www.pinterest.com/user_name/";
    for (String suffix : new String[] {"", "_pins/", "_saved/", "_saved/?view=all"})
      assertTrue(Saves.landing(root + suffix));
    assertFalse(Saves.landing(root + "photos/"));
    assertEquals("", Saves.profile(root + "_created/"));
    assertEquals("", Saves.profile("https://www.pinterest.com/search/pins/"));
    assertEquals("", Saves.profile("https://evil.test/user/"));
    try (ActivityController<Main> c = Robolectric.buildActivity(Main.class).setup()) {
      Main m = c.get();
      // Clear only the shared Robolectric sandbox database, before testing an empty profile.
      sql("DELETE FROM job");
      sql("DELETE FROM pic");
      sql("DELETE FROM board");
      assertEquals("0", one("select count(*) from board"));
      Main.SaveScan session = new Main.SaveScan("user_name", 0);
      String id = session.id, url = "https://i.pinimg.com/test.jpg";
      Saves.put(id, "11", url, "");
      Saves.put(id, "11", url, "");
      Saves.put(id, "12", url, "");
      assertEquals("2", one("select count(*) from pic"));
      session.ids.add("11");
      m.finishSaves(session);
      assertEquals(2, m.page);
      assertEquals(1, enqueue("A"));
      assertEquals("个人收藏", one("select folder from job"));
      sql("UPDATE job SET state=1");
      assertEquals(0, enqueue("A"));
      String loose = Saves.key("user_name", true);
      Saves.put(loose, "21", url, "");
      Saves.preview(loose, java.util.Collections.singleton("21"));
      assertEquals("0", one("SELECT sel FROM board WHERE id=?", id));
      assertEquals(1, enqueue("D"));
      assertEquals("未整理", one("select folder from job where dest='D'"));
      assertNotEquals(loose, Saves.key("second_account", true));
      m.show(1);
    }
  }
}
