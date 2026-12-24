package com.axonivy.product.listing;

import java.lang.module.ModuleDescriptor.Version;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.axonivy.product.listing.crawler.JobsCrawler.Job;

/**
 * A crawled {@link Job}, prepared for people to read.
 */
record Download(Product product, String release, String variant, LocalDate buildDate, String fileName, String url) {

  enum Product {
    DESIGNER("Designer"),
    ENGINE("Engine"),
    VSCODE_DESIGNER("VS Code Designer");

    private final String label;

    Product(String label) {
      this.label = label;
    }

    String label() {
      return label;
    }
  }

  /** e.g. vscode-designer-15-1-151.0.2026122411.vsix or vscode-designer-14-140.4.2026122409.vsix */
  private static final Pattern VSCODE_RELEASE = Pattern.compile("^vscode-designer-(\\d+)(?:-(\\d+))?-");
  private static final Pattern MAJOR_MINOR = Pattern.compile("^(\\d+)\\.(\\d+)");
  private static final Pattern VSCODE_DATE = Pattern.compile("\\.(\\d{4})(\\d{2})(\\d{2})\\d*\\.vsix$");
  /** two-digit year, e.g. AxonIvyEngine15.1.0.2612241209_All_x64.zip */
  private static final Pattern PRODUCT_DATE = Pattern.compile("\\.(\\d{2})(\\d{2})(\\d{2})\\d{4}_");

  static Download of(Job job) {
    var product = switch (job.artifact()) {
      case "Designer" -> Product.DESIGNER;
      case "vscode-designer" -> Product.VSCODE_DESIGNER;
      default -> Product.ENGINE;
    };
    return new Download(product, toRelease(product, job), toVariant(product, job), toBuildDate(product, job.text()), job.text(),
        job.url());
  }

  /** Groups by release, newest release first. */
  static TreeMap<String, List<Download>> byRelease(List<Download> downloads) {
    return downloads.stream()
        .sorted(Comparator.comparing(Download::product).thenComparing(Download::variant))
        .collect(Collectors.groupingBy(Download::release,
            () -> new TreeMap<>(Comparator.comparing(Version::parse).reversed()),
            Collectors.toList()));
  }

  /** Every word of the query has to occur, in any order. */
  boolean matches(String query) {
    var text = String.join(" ", product.label(), release, variant, fileName).toLowerCase(Locale.ROOT);
    return Arrays.stream(query.toLowerCase(Locale.ROOT).split("\\s+")).allMatch(text::contains);
  }

  private static String toRelease(Product product, Job job) {
    if (product == Product.VSCODE_DESIGNER) {
      var matcher = VSCODE_RELEASE.matcher(job.text());
      if (matcher.find()) {
        return matcher.group(1) + "." + (matcher.group(2) == null ? "0" : matcher.group(2));
      }
    }
    var matcher = MAJOR_MINOR.matcher(job.version());
    return matcher.find() ? matcher.group() : job.version();
  }

  private static String toVariant(Product product, Job job) {
    if (product == Product.VSCODE_DESIGNER) {
      return "Extension";
    }
    var os = switch (job.os()) {
      case "All" -> "All platforms";
      case "Slim_All" -> "Slim, all platforms";
      default -> job.os().replace('_', ' ');
    };
    return (os + " " + job.platform()).strip();
  }

  private static LocalDate toBuildDate(Product product, String fileName) {
    var vscode = product == Product.VSCODE_DESIGNER;
    var matcher = (vscode ? VSCODE_DATE : PRODUCT_DATE).matcher(fileName);
    if (!matcher.find()) {
      return null;
    }
    var year = Integer.parseInt(matcher.group(1));
    try {
      return LocalDate.of(vscode ? year : 2000 + year, Integer.parseInt(matcher.group(2)),
          Integer.parseInt(matcher.group(3)));
    } catch (DateTimeException ex) {
      return null;
    }
  }
}
