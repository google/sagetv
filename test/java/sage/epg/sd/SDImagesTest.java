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

import org.testng.annotations.Test;
import sage.Show;
import sage.epg.sd.json.images.SDImage;
import sage.epg.sd.json.images.SDProgramImages;
import sage.epg.sd.json.map.SDLineupMap;
import sage.epg.sd.json.map.station.SDLogo;
import sage.epg.sd.json.map.station.SDStation;
import sage.epg.sd.json.programs.SDProgram;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

public class SDImagesTest extends DeserializeTest
{
  private void verifyImages(SDImage[] images, byte[][] packedImages, int showcardID, int expected)
  {
    assert packedImages.length == expected : "Expected " + expected + " indexes, got " + packedImages.length;
    Set<SDImage> foundImages = new HashSet<>();
    for (int i = 1; i < packedImages.length; i++)
    {
      assert packedImages[i] != null : "Index " + i + " was null!";
      boolean exists = false;
      String decoded = SDImages.decodeShowImageUrl(showcardID, packedImages[i]);
      for (SDImage image : images)
      {
        if (image.getUri().equals(decoded))
        {
          // Duplicate URLs are also not acceptable.
          if (!foundImages.add(image))
            continue;

          exists = true;
          break;
        }
      }

      assert exists : "The decoded URL '" + decoded + "' did not exist in the original image collection.";
    }

    for (int i = 0; i < packedImages[0].length; i++)
    {
      if (packedImages[0][i] == 0)
      {
        int count = SDImages.getImageCount(i, packedImages);
        assert count == 0 : "Expected count to be == 0, got " + count;
        continue;
      }

      int count = SDImages.getImageCount(i, packedImages);
      assert count > 0 : "Expected count to be > 0, got " + count;
      for (int j = 0; j < count; j++)
      {
        // Verify that every image type in the array is returnable.
        String url = SDImages.getImageUrl(showcardID, packedImages, j, i);
        assert url != null : "Expected a URL for index=" + j + " imageTypeIndex=" + i + ", got null.";
      }

      // Verify that if we request an invalid index for this type, it doesn't return anything.
      String url = SDImages.getImageUrl(showcardID, packedImages, count, i);
      assert url == null : "Expected null for index=" + count + " imageTypeIndex=" + i + ", got " + url;
    }
  }

  @Test(groups = {"gson", "schedulesDirect", "images", "series" })
  public void seriesEncodingTest() throws IOException
  {
    String programImages = "epg/sd/json/images/programImagesShow.json";
    SDProgramImages images[] = deserialize(programImages, SDProgramImages[].class);
    int[] showcardID = new int[1];
    byte[][] packedImages = SDImages.encodeImages(images[0].getImages(), showcardID, SDImages.ENCODE_SERIES_ONLY);
    verifyImages(images[0].getImages(), packedImages, showcardID[0], 5);

    showcardID[0] = 0;
    packedImages = SDImages.encodeImages(images[0].getImages(), showcardID, SDImages.ENCODE_ALL);
    assert packedImages.length == 0;
  }

  @Test(groups = {"gson", "schedulesDirect", "images", "movie" })
  public void movieEncodingTest() throws IOException
  {
    String programImages = "epg/sd/json/images/programImagesMovie.json";
    SDProgramImages images[] = deserialize(programImages, SDProgramImages[].class);
    int[] showcardID = new int[1];
    byte[][] packedImages = SDImages.encodeImages(images[0].getImages(), showcardID, SDImages.ENCODE_ALL);
    verifyImages(images[0].getImages(), packedImages, showcardID[0], 22);
  }

  @Test(groups = {"gson", "schedulesDirect", "images", "episode" })
  public void episodeEncodingTest() throws IOException
  {
    String episode = "epg/sd/json/programs/programEpisode.json";
    SDProgram program = deserialize(episode, SDProgram.class);
    int[] showcardID = new int[1];
    byte[][] packedImages = SDImages.encodeEpisodeImage(program.getEpisodeImage(), showcardID);
    assert packedImages.length == 2;
    assert SDImages.getImageCount(SDImages.getSDIndexForShowType(Show.IMAGE_PHOTO_THUMB_TALL), packedImages) == 1;
  }

  @Test(groups = {"schedulesDirect", "images", "channelLogo" })
  public void channelLogoURLRoundTripTest()
  {
    String[] urls = {
      "https://logos.json.schedulesdirect.org/stationLogos/s28711_dark_360w_270h.png?v=c67e14989b4756c3c672",
      "https://logos.json.schedulesdirect.org/stationLogos/s28711_dark_360w_270h.png?v=123&other=value.png",
      "https://schedulesdirect-api20141201-logos.s3.dualstack.us-east-1.amazonaws.com/stationLogos/s28711_dark_360w_270h.png",
      "https://s3.amazonaws.com/schedulesdirect/assets/stationLogos/s28711_h3_aa.png?v=c67e14989b4756c3c672",
      "https://s3.amazonaws.com/schedulesdirect/assets/stationLogos/s28711_h3_aa.png",
      "https://s3.amazonaws.com/schedulesdirect/assets/stationLogos/custom.png",
      "https://schedulesdirect-api20141201.s3.us-east-1.amazonaws.com/assets/stationLogos/s28711_dark_360w_270h.png",
      "https://logos.json.schedulesdirect.org/stationLogos/s28711.jpg",
      "https://logos.json.schedulesdirect.org/stationLogos/s28711",
      "https://logos.json.schedulesdirect.org/stationLogos/s28711.png#logo.png",
      "http://logos.json.schedulesdirect.org/stationLogos/s28711.png"
    };

    int[] logoID = new int[1];
    for (String url : urls)
    {
      byte[] encodedLogo = SDImages.encodeLogoURL(url, logoID);
      String decodedLogo = SDImages.decodeLogoURL(encodedLogo, logoID[0]);
      assert url.equals(decodedLogo) : "Logo URL changed: " + decodedLogo;
    }
  }

  @Test(groups = {"schedulesDirect", "images", "channelLogo" })
  public void sdLogoURLIdentificationTest() throws IOException
  {
    String[] sdURLs = {
      "https://logos.json.schedulesdirect.org/stationLogos/s28711_dark_360w_270h.png?v=c67e14989b4756c3c672",
      "https://LOGOS.JSON.SCHEDULESDIRECT.ORG/stationLogos/s28711.png",
      "https://schedulesdirect-api20141201-logos.s3.dualstack.us-east-1.amazonaws.com/stationLogos/s28711_dark_360w_270h.png",
      // A renamed or new Schedules Direct host or path needs no SageTV release.
      "https://cdn.json.schedulesdirect.org/stationLogos/s28711.png?v=c67e14989b4756c3c672",
      "https://cdn.json.schedulesdirect.org/images/a/assets/p123.jpg?Expires=1&Signature=x&Key-Pair-Id=y",
      "https://logos.json.schedulesdirect.org/other/s28711.png",
      "https://images.schedulesdirect.org/s28711.png",
      "https://schedulesdirect.org/s28711.png",
      "https://logos.json.schedulesdirect.org./stationLogos/s28711.png",
      "https://json.schedulesdirect.org/20141201/image/example.jpg",
      // Schedules Direct S3 buckets, any naming style.
      "https://schedulesdirect-api20141201-logos.s3.dualstack.us-east-1.amazonaws.com/other/s28711.png",
      "https://schedulesdirect-api20141201.s3.us-east-1.amazonaws.com/assets/p123.jpg",
      "https://schedulesdirect-api20141201.s3.amazonaws.com/assets/p123.jpg",
      "https://s3.amazonaws.com/schedulesdirect/assets/stationLogos/s28711_h3_aa.png",
      "https://s3.us-east-1.amazonaws.com/schedulesdirect-api20141201-logos/stationLogos/s28711.png"
    };
    for (String url : sdURLs)
      assert SDImages.isSDLogoURL(new java.net.URL(url)) : "Schedules Direct URL not recognized: " + url;

    String[] otherURLs = {
      "http://logos.json.schedulesdirect.org/stationLogos/s28711.png",
      "ftp://logos.json.schedulesdirect.org/stationLogos/s28711.png",
      "https://logos.json.schedulesdirect.org.example.com/stationLogos/s28711.png",
      "https://logos.json.schedulesdirect.org@other.example.com/stationLogos/s28711.png",
      "https://notschedulesdirect.org/s28711.png",
      "https://schedulesdirect.org.example.com/s28711.png",
      "https://other.example.com/stationLogos/s28711.png",
      "https://s3.amazonaws.com/other/assets/stationLogos/s28711.png",
      "https://other-bucket.s3.us-east-1.amazonaws.com/schedulesdirect/s28711.png",
      "https://schedulesdirect.example.com/s28711.png",
      "https://schedulesdirect-fake.example.amazonaws.com.evil.example/s28711.png"
    };
    for (String url : otherURLs)
      assert !SDImages.isSDLogoURL(new java.net.URL(url)) : "Unrelated URL recognized as Schedules Direct: " + url;
    assert !SDImages.isSDLogoURL(null);
  }

  @Test(groups = {"schedulesDirect", "images", "channelLogo" })
  public void legacyChannelLogoDecodingTest()
  {
    // Construct previously stored records independently of the current encoder.
    String[] payloads = {" h3_aa", " custom", " logos.example.org/station"};
    int[] attributes = {0xC0, 0x80, 0};
    String[] expected = {
      "https://s3.amazonaws.com/schedulesdirect/assets/stationLogos/s28711_h3_aa.png",
      "https://s3.amazonaws.com/schedulesdirect/assets/stationLogos/custom.png",
      "https://logos.example.org/station.png"
    };

    for (int i = 0; i < payloads.length; i++)
    {
      byte[] encodedLogo = payloads[i].getBytes(StandardCharsets.UTF_8);
      encodedLogo[0] = (byte) attributes[i];
      assert expected[i].equals(SDImages.decodeLogoURL(encodedLogo, 28711));
      int[] logoID = new int[1];
      assert java.util.Arrays.equals(encodedLogo, SDImages.encodeLogoURL(expected[i], logoID));
    }
    assert SDImages.decodeLogoURL(new byte[0], 0) == null;
  }

  @Test(groups = {"gson", "schedulesDirect", "images", "channelLogo" })
  public void channelLogoEncodingTest() throws IOException
  {
    // Source: https://json.schedulesdirect.org/20141201/lineups/USA-PA67431-X
    String cable = "epg/sd/json/map/mapCable.json";
    SDLineupMap lineupMap = deserialize(cable, SDLineupMap.class);
    lineupMap.getStations()[0].getLogo().getURL();

    for (SDStation station : lineupMap.getStations())
    {
      SDLogo logo = station.getLogo();
      if (logo != null)
      {
        int logoID[] = new int[1];
        byte[] encodedLogo = SDImages.encodeLogoURL(logo.getURL(), logoID);
        String decodedLogo = SDImages.decodeLogoURL(encodedLogo, logoID[0]);
        assert logo.getURL().equals(decodedLogo);
      }
    }
  }
}
