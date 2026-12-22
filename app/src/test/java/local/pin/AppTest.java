package local.pin;

import static local.pin.Store.*;
import static org.junit.Assert.*;

import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class AppTest {
  @org.junit.After
  public void closeTestStore() {
    if (Store.db != null) {
      Store.db.close();
      Store.db = null;
    }
  }

  @Test
  public void opensScreensAndPersistsQueue() {
    try (ActivityController<Main> controller = Robolectric.buildActivity(Main.class).setup()) {
      Main m = controller.get();
      assertEquals("A", m.dest());
      assertEquals(6, m.bar.getChildCount());
      for (int i = 0; i < 6; i++) {
        m.show(i);
        assertTrue(m.body.getChildCount() > 0);
      }
      board("123", "画板", "", 2);
      sql("UPDATE board SET sel=1 WHERE id='123'");
      pic("123", "45", "https://i.pinimg.com/test.png", "", "分区");
      pic("123", "46", "https://i.pinimg.com/test.png", "", "");
      m.show(1);
      m.show(2);
      m.all(0);
      assertEquals(0, enqueue("A"));
      m.all(1);
      assertEquals(2, enqueue("A"));
      assertEquals("画板/分区", one("SELECT folder FROM job WHERE p='45'"));
      sql("UPDATE job SET state=1");
      assertEquals(0, enqueue("A"));
      m.show(3);
      m.show(4);
      m.show(5);
      m.set("D");
      assertEquals(2, enqueue(m.dest()));
      m.set("A");
      assertEquals("4", one("SELECT count(*) FROM job"));
    }
  }
}
