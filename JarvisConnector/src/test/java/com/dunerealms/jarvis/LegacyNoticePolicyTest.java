package com.dunerealms.jarvis;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class LegacyNoticePolicyTest {
 @Test void retiredNoticesAreSuppressedWithoutCatchingGuildOrPlayerText(){
  assertTrue(LegacyNoticePolicy.blocked("§6[CHOAM] New server spice contracts are available! /dune serverjobs"));
  assertTrue(LegacyNoticePolicy.blocked("[Spacing Guild] Our Navigators have detected a bloom"));
  assertTrue(LegacyNoticePolicy.blocked("[Arrakis] Shai-Hulud stirs beneath the sands"));
  assertFalse(LegacyNoticePolicy.blocked("§6Spacing Guild · boarding opens in 05:00"));
  assertFalse(LegacyNoticePolicy.blocked("[Spacing Guild] Transport to Spacing Guild is boarding"));
  assertFalse(LegacyNoticePolicy.blocked("player: I saw [CHOAM] mentioned on the website"));
  assertFalse(LegacyNoticePolicy.blocked("J.A.R.V.I.S. · Open your Mentat Report"));
 }
}
