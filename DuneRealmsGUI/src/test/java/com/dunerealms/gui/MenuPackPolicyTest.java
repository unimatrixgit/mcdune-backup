package com.dunerealms.gui;
import org.junit.jupiter.api.Test;import static org.junit.jupiter.api.Assertions.*;
class MenuPackPolicyTest {
 @Test void onlyExactImmutableBuiltOverlayIsAccepted(){String source="a".repeat(40),sha="b".repeat(40),sha256="c".repeat(64);String url="https://www.dunerealms.com/downloads/DuneRealms-Menu-"+source+".zip";assertNotNull(MenuPackPolicy.select(url,sha,sha256,source));assertNull(MenuPackPolicy.select(url,sha,sha256,"d".repeat(40)));assertNull(MenuPackPolicy.select("https://www.dunerealms.com/downloads/DuneRealms-Network-Artwork-v6.zip",sha,sha256,source));assertNull(MenuPackPolicy.select(url,"bad",sha256,source));assertNull(MenuPackPolicy.select(null,sha,sha256,source));}
}
