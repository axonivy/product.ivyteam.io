package com.axonivy.product.listing;

import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.axonivy.product.listing.Download.Product;
import com.axonivy.product.listing.crawler.Crawler;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Header;
import com.vaadin.flow.component.html.ListItem;
import com.vaadin.flow.component.html.Main;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Section;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.html.UnorderedList;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.Location;
import com.vaadin.flow.router.QueryParameters;
import com.vaadin.flow.router.Route;

@Route("")
public class HomeView extends Div implements BeforeEnterObserver {

  private static final Logger LOGGER = LoggerFactory.getLogger(HomeView.class);
  private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
  private static final String QUERY_PARAM = "q";
  private static final String PRODUCT_PARAM = "product";

  /** Runs in the browser, as clipboard access requires a direct user gesture. */
  private static final String COPY_ON_CLICK = """
      const button = this, label = button.textContent;
      button.addEventListener('click', async () => {
        let copied = true;
        try {
          await navigator.clipboard.writeText($0);
        } catch (e) {
          // no clipboard API on plain http
          const area = document.createElement('textarea');
          area.value = $0;
          document.body.append(area);
          area.select();
          copied = document.execCommand('copy');
          area.remove();
          button.focus();
        }
        button.textContent = copied ? 'Copied' : 'Copy failed';
        clearTimeout(button.resetLabel);
        button.resetLabel = setTimeout(() => button.textContent = label, 2000);
      });
      """;

  private final TextField search = new TextField();
  private final Select<Product> product = new Select<>();
  private final Paragraph status = new Paragraph();
  private final Div releases = new Div();

  private List<Download> downloads = List.of();
  private boolean initialized;

  public HomeView() {
    addClassName("listing");

    search.setPlaceholder("Search, e.g. 14.0 windows");
    search.setAriaLabel("Search builds");
    search.setPrefixComponent(VaadinIcon.SEARCH.create());
    search.setClearButtonVisible(true);
    search.setValueChangeMode(ValueChangeMode.LAZY);
    search.setValueChangeTimeout(200);
    search.addClassName("listing-search");

    product.setAriaLabel("Product");
    product.setItems(Product.values());
    product.setEmptySelectionAllowed(true);
    product.setEmptySelectionCaption("All products");
    product.setPlaceholder("All products");
    product.setItemLabelGenerator(p -> p == null ? "All products" : p.label());

    status.addClassName("listing-status");
    status.getElement().setAttribute("role", "status");

    var intro = new Paragraph("The latest successful Jenkins build of every maintained release.");
    var header = new Header(new H1("Axon Ivy Product Listing"), intro);
    var filters = new Div(search, product);
    filters.addClassName("listing-filters");
    filters.getElement().setAttribute("role", "search");
    add(header, new Main(filters, status, releases));

    load();
  }

  @Override
  public void beforeEnter(BeforeEnterEvent event) {
    if (initialized) {
      return;
    }
    initialized = true;
    var params = event.getLocation().getQueryParameters();
    search.setValue(params.getSingleParameter(QUERY_PARAM).orElse(""));
    params.getSingleParameter(PRODUCT_PARAM).flatMap(HomeView::toProduct).ifPresent(product::setValue);
    search.addValueChangeListener(e -> filterChanged());
    product.addValueChangeListener(e -> filterChanged());
    render();
  }

  private void load() {
    try {
      downloads = Crawler.jobs().stream().map(Download::of).toList();
    } catch (RuntimeException ex) {
      LOGGER.error("Could not load builds from Jenkins", ex);
      downloads = List.of();
    }
  }

  private void filterChanged() {
    var params = new LinkedHashMap<String, String>();
    if (!query().isEmpty()) {
      params.put(QUERY_PARAM, query());
    }
    if (product.getValue() != null) {
      params.put(PRODUCT_PARAM, toParam(product.getValue()));
    }
    UI.getCurrent().getPage().getHistory().replaceState(null, new Location("", QueryParameters.simple(params)));
    render();
  }

  private void render() {
    releases.removeAll();
    if (downloads.isEmpty()) {
      status.setText("");
      releases.add(message("No builds available",
          "Jenkins returned no builds. It may be down or restarting.",
          new Button("Try again", e -> {
            load();
            render();
          })));
      return;
    }

    var found = downloads.stream()
        .filter(d -> product.getValue() == null || d.product() == product.getValue())
        .filter(d -> d.matches(query()))
        .toList();
    status.setText(found.size() == downloads.size()
        ? downloads.size() + " builds"
        : found.size() + " of " + downloads.size() + " builds");
    if (found.isEmpty()) {
      releases.add(message("No matching builds",
          "Try a version, a product or an operating system.",
          new Button("Clear filters", e -> {
            search.clear();
            product.clear();
          })));
      return;
    }
    Download.byRelease(found).entrySet().stream().map(HomeView::release).forEach(releases::add);
  }

  private static Component release(Map.Entry<String, List<Download>> release) {
    var title = new H2(release.getKey());
    title.setId("release-" + release.getKey());
    var list = new UnorderedList();
    release.getValue().stream().map(HomeView::row).forEach(list::add);
    var section = new Section(title, list);
    section.addClassName("release");
    section.getElement().setAttribute("aria-labelledby", "release-" + release.getKey());
    return section;
  }

  private static ListItem row(Download download) {
    var name = new Span(download.product().label());
    name.addClassName("build-product");
    var variant = new Span(download.variant());
    variant.addClassName("build-variant");
    var file = new Span(download.fileName());
    file.addClassName("build-file");

    var link = new Anchor(download.url());
    link.addClassName("build-link");
    link.add(VaadinIcon.DOWNLOAD_ALT.create(), new Div(new Div(name, new Span(" "), variant), file));

    var date = new Span(download.buildDate() == null ? "" : DATE.format(download.buildDate()));
    date.addClassName("build-date");

    var copy = new Button("Copy link");
    copy.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
    copy.getElement().setAttribute("aria-description", download.fileName());
    copy.getElement().executeJs(COPY_ON_CLICK, download.url());

    var row = new ListItem(link, date, copy);
    row.addClassName("build");
    return row;
  }

  private static Component message(String title, String text, Button action) {
    var message = new Div(new H2(title), new Paragraph(text), action);
    message.addClassName("listing-message");
    return message;
  }

  private String query() {
    return search.getValue().strip();
  }

  private static String toParam(Product product) {
    return product.name().toLowerCase(Locale.ROOT).replace('_', '-');
  }

  private static Optional<Product> toProduct(String param) {
    return Arrays.stream(Product.values()).filter(p -> toParam(p).equals(param)).findFirst();
  }
}
