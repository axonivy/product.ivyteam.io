package com.axonivy.product.listing;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.axonivy.product.listing.Download.Product;
import com.axonivy.product.listing.crawler.JobsCrawler.Job;

class TestDownload {

  private static final Download SLIM = Download.of(
      new Job("Engine", "15.1.0", "Slim_All", "x64", "AxonIvyEngine15.1.0.2612241209_Slim_All_x64.zip", "slim"));
  private static final Download WINDOWS = Download.of(
      new Job("Designer", "12.0.22", "Windows", "x64", "AxonIvyDesigner12.0.22.2612241205_Windows_x64.zip", "win"));
  private static final Download VSCODE_15_1 = Download.of(
      new Job("vscode-designer", "151.0", "", "", "vscode-designer-15-1-151.0.2026122411.vsix", "vscode15"));
  private static final Download VSCODE_14 = Download.of(
      new Job("vscode-designer", "140.4", "", "", "vscode-designer-14-140.4.2026122409.vsix", "vscode14"));

  @Test
  void of() {
    assertThat(SLIM).isEqualTo(new Download(Product.ENGINE, "15.1", "Slim, all platforms x64",
        LocalDate.of(2026, 12, 24), "AxonIvyEngine15.1.0.2612241209_Slim_All_x64.zip", "slim"));
    assertThat(WINDOWS.release()).isEqualTo("12.0");
    assertThat(WINDOWS.variant()).isEqualTo("Windows x64");
  }

  @Test
  void of_vscode() {
    assertThat(VSCODE_15_1.release()).isEqualTo("15.1");
    assertThat(VSCODE_15_1.buildDate()).isEqualTo(LocalDate.of(2026, 12, 24));
    assertThat(VSCODE_14.release()).isEqualTo("14.0");
  }

  @Test
  void of_unknownBuildDate() {
    var download = Download.of(new Job("Engine", "15.1.0", "All", "x64", "AxonIvyEngine_All_x64.zip", ""));
    assertThat(download.buildDate()).isNull();
  }

  @Test
  void byRelease() {
    var releases = Download.byRelease(List.of(VSCODE_14, WINDOWS, VSCODE_15_1, SLIM));
    assertThat(releases.keySet()).containsExactly("15.1", "14.0", "12.0");
    assertThat(releases.get("15.1")).containsExactly(SLIM, VSCODE_15_1);
  }

  @Test
  void matches() {
    assertThat(WINDOWS.matches("")).isTrue();
    assertThat(WINDOWS.matches("windows 12.0")).isTrue();
    assertThat(WINDOWS.matches("windows 14.0")).isFalse();
    assertThat(VSCODE_14.matches("VS Code")).isTrue();
  }
}
