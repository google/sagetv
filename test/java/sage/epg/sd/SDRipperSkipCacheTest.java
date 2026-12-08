/*
 * Copyright 2015 The SageTV Authors. All Rights Reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *  http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package sage.epg.sd;

import org.testng.Assert;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;
import sage.TestUtils;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class SDRipperSkipCacheTest
{
  @BeforeClass
  public void setUpSage() throws Throwable
  {
    TestUtils.initializeSageTVForTesting();
  }

  @Test(groups = {"schedulesDirect", "cache", "imageSkip"})
  public void loadImageSkipSetReturnsEmptyWhenFileDoesNotExist() throws Exception
  {
    SDRipper ripper = new SDRipper(1);
    Path tempDir = Files.createTempDirectory("sd-skip-cache-missing-");
    Path cachePath = tempDir.resolve("missing.cache");

    Map<String, Long> loaded = invokeLoadImageSkipSet(ripper, cachePath.toString());

    Assert.assertNotNull(loaded, "Expected a non-null Map for missing cache file.");
    Assert.assertTrue(loaded.isEmpty(), "Expected an empty Map for missing cache file.");

    Files.deleteIfExists(cachePath);
    Files.deleteIfExists(tempDir);
  }

  @Test(groups = {"schedulesDirect", "cache", "imageSkip"})
  public void saveAndLoadImageSkipSetRoundTrip() throws Exception
  {
    SDRipper ripper = new SDRipper(1);
    Path tempDir = Files.createTempDirectory("sd-skip-cache-roundtrip-");
    Path cachePath = tempDir.resolve("program.cache");

    long now = System.currentTimeMillis();
    Map<String, Long> expected = new HashMap<>();
    expected.put("EP000000000001", now);
    expected.put("SH000000000002", now);
    expected.put("  SH000000000003  ", now);
    invokeSaveImageSkipSet(ripper, cachePath.toString(), expected);

    Map<String, Long> loaded = invokeLoadImageSkipSet(ripper, cachePath.toString());

    Assert.assertEquals(loaded.size(), 3, "Expected all non-empty values to be persisted.");
    Assert.assertTrue(loaded.containsKey("EP000000000001"), "Program id should be present.");
    Assert.assertTrue(loaded.containsKey("SH000000000002"), "Series id should be present.");
    Assert.assertTrue(loaded.containsKey("SH000000000003"), "Trimmed values should be persisted without surrounding whitespace.");
    Assert.assertEquals(loaded.get("EP000000000001").longValue(), now, "Timestamp should round trip.");

    Files.deleteIfExists(cachePath);
    Files.deleteIfExists(tempDir);
  }

  @Test(groups = {"schedulesDirect", "cache", "imageSkip"})
  public void saveImageSkipSetSkipsNullAndBlankValues() throws Exception
  {
    SDRipper ripper = new SDRipper(1);
    Path tempDir = Files.createTempDirectory("sd-skip-cache-filter-");
    Path cachePath = tempDir.resolve("person.cache");

    long now = System.currentTimeMillis();
    Map<String, Long> source = new HashMap<>();
    source.put("", now);
    source.put("  ", now);
    source.put("PR1234567890", now);
    source.put(null, now);
    invokeSaveImageSkipSet(ripper, cachePath.toString(), source);

    Map<String, Long> loaded = invokeLoadImageSkipSet(ripper, cachePath.toString());

    Assert.assertEquals(loaded.size(), 1, "Only one valid value should be persisted.");
    Assert.assertTrue(loaded.containsKey("PR1234567890"), "The valid person id should be persisted.");

    Files.deleteIfExists(cachePath);
    Files.deleteIfExists(tempDir);
  }

  @Test(groups = {"schedulesDirect", "cache", "imageSkip"})
  public void loadImageSkipSetCollapsesDuplicateLines() throws Exception
  {
    SDRipper ripper = new SDRipper(1);
    Path tempDir = Files.createTempDirectory("sd-skip-cache-dupes-");
    Path cachePath = tempDir.resolve("dupes.cache");

    long now = System.currentTimeMillis();
    Files.write(cachePath,
      Arrays.asList("EP000000000100|" + now, "EP000000000100|" + now, "SH000000000200|" + now, "SH000000000200|" + now),
      StandardCharsets.UTF_8);

    Map<String, Long> loaded = invokeLoadImageSkipSet(ripper, cachePath.toString());

    Assert.assertEquals(loaded.size(), 2, "Duplicate cache lines should collapse to unique entries.");
    Assert.assertTrue(loaded.containsKey("EP000000000100"), "Expected EP id to be present.");
    Assert.assertTrue(loaded.containsKey("SH000000000200"), "Expected SH id to be present.");

    Files.deleteIfExists(cachePath);
    Files.deleteIfExists(tempDir);
  }

  @Test(groups = {"schedulesDirect", "cache", "imageSkip"})
  public void loadImageSkipSetExpiresOldAndLegacyEntries() throws Exception
  {
    SDRipper ripper = new SDRipper(1);
    Path tempDir = Files.createTempDirectory("sd-skip-cache-expiry-");
    Path cachePath = tempDir.resolve("expiry.cache");

    long now = System.currentTimeMillis();
    long old = now - 90L * 24 * 60 * 60 * 1000; // older than the 60 day default
    Files.write(cachePath,
      Arrays.asList(
        "123456|" + now,   // recent entry is kept
        "234567|" + old,   // expired entry is retried
        "345678",          // legacy format without a timestamp is retried
        "456789|notanumber"), // unparseable timestamp is treated as legacy
      StandardCharsets.UTF_8);

    Map<String, Long> loaded = invokeLoadImageSkipSet(ripper, cachePath.toString());

    Assert.assertEquals(loaded.size(), 1, "Only the recent entry should be kept.");
    Assert.assertTrue(loaded.containsKey("123456"), "The recent entry should be present.");

    Files.deleteIfExists(cachePath);
    Files.deleteIfExists(tempDir);
  }

  @Test(groups = {"schedulesDirect", "cache", "imageRefresh"})
  public void recordDeadImageUrlQueuesAndPersistsSDUrlsOnly() throws Exception
  {
    Path queueFile = Paths.get("sdimgrefreshperson");
    resetImageRefreshQueue();
    Files.deleteIfExists(queueFile);
    try
    {
      String sdUrl = SDSession.URL_VERSIONED + "/image/assets/dead_image_test.jpg";

      // Non SD URLs are ignored.
      SDRipper.recordDeadImageUrl(null);
      SDRipper.recordDeadImageUrl("https://example.com/image.jpg");
      Assert.assertFalse(Files.exists(queueFile), "Non SD URLs should not be recorded.");

      // SD URLs are recorded once.
      SDRipper.recordDeadImageUrl(sdUrl);
      SDRipper.recordDeadImageUrl(sdUrl);
      List<String> lines = Files.readAllLines(queueFile, StandardCharsets.UTF_8);
      Assert.assertEquals(lines.size(), 1, "The same URL should only be recorded once.");
      Assert.assertEquals(lines.get(0), sdUrl, "The recorded URL should match.");

      // The queue survives a restart (static state reset) and still dedupes.
      resetImageRefreshQueue();
      SDRipper.recordDeadImageUrl(sdUrl);
      lines = Files.readAllLines(queueFile, StandardCharsets.UTF_8);
      Assert.assertEquals(lines.size(), 1, "The persisted queue should prevent duplicates after a restart.");
    }
    finally
    {
      resetImageRefreshQueue();
      Files.deleteIfExists(queueFile);
    }
  }

  private static void resetImageRefreshQueue() throws Exception
  {
    Field field = SDRipper.class.getDeclaredField("pendingImageRefreshUrls");
    field.setAccessible(true);
    field.set(null, null);
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Long> invokeLoadImageSkipSet(SDRipper ripper, String fileName) throws Exception
  {
    Method method = SDRipper.class.getDeclaredMethod("loadImageSkipSet", String.class);
    method.setAccessible(true);
    return (Map<String, Long>) method.invoke(ripper, fileName);
  }

  private static void invokeSaveImageSkipSet(SDRipper ripper, String fileName, Map<String, Long> values) throws Exception
  {
    Method method = SDRipper.class.getDeclaredMethod("saveImageSkipSet", String.class, Map.class);
    method.setAccessible(true);
    method.invoke(ripper, fileName, values);
  }
}
