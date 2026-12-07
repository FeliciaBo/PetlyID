package se.petly.petlyid.archive;

import jakarta.persistence.EntityManager;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.thymeleaf.ITemplateEngine;
import org.thymeleaf.context.Context;
import se.petly.petlyid.pet.Pet;
import se.petly.petlyid.pet.PetRepository;
import se.petly.petlyid.web.PublicController;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Builds a static, read-only copy of every tag page as a zip. Pushed to the petlyid.github.io
 * repo, it replaces the redirect if the app is ever shut down, so printed tags keep working.
 * It is also a backup of all public tag info.
 *
 * Zip layout (GitHub Pages serves /t/CODE from t/CODE/index.html):
 *   index.html, 404.html, .nojekyll, css/..., (images/, fonts/ ...), t/CODE/index.html
 *
 * Pages are rendered with the SAME templates as the live site, with archive=true: no menu,
 * no edit or activate links, no forms or scripts, and relative links only.
 */
@Service
public class ArchiveService {

    private static final int PAGE_SIZE = 200;
    private static final Locale SWEDISH = Locale.forLanguageTag("sv");

    private final PetRepository pets;
    private final ITemplateEngine templates;
    private final EntityManager entityManager;

    public ArchiveService(PetRepository pets, ITemplateEngine templates, EntityManager entityManager) {
        this.pets = pets;
        this.templates = templates;
        this.entityManager = entityManager;
    }

    /**
     * Writes the zip to {@code out}. Read-only transaction: plain SELECTs, no table locks,
     * so normal traffic isn't blocked. Tags are read a page at a time and the zip is
     * streamed, so memory use stays small however many tags there are.
     */
    @Transactional(readOnly = true)
    public void writeArchive(OutputStream out) throws IOException {
        ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8);

        addText(zip, ".nojekyll", ""); // tell GitHub Pages to serve the files as they are
        addText(zip, "index.html", render("archive-home", "", Map.of("notFound", false)));
        // 404.html is served for ANY unknown path, at any depth, so it links from the site root
        addText(zip, "404.html", render("archive-home", "/", Map.of("notFound", true)));
        addStaticFiles(zip);

        Pageable page = PageRequest.of(0, PAGE_SIZE, Sort.by("code"));
        Slice<Pet> slice;
        do {
            slice = pets.findAllBy(page);
            for (Pet pet : slice) {
                addText(zip, "t/" + pet.getCode() + "/index.html",
                        render(PublicController.tagView(pet), "../../", Map.of("pet", pet)));
            }
            entityManager.clear(); // forget this page's tags before loading the next
            page = slice.nextPageable();
        } while (slice.hasNext());

        zip.finish(); // the caller owns (and closes) the output stream
    }

    private String render(String template, String root, Map<String, Object> variables) {
        Context context = new Context(SWEDISH);
        context.setVariable("archive", true);
        context.setVariable("root", root);
        context.setVariables(variables);
        return templates.process(template, context);
    }

    /** Copies everything under src/main/resources/static (css, and later images and fonts). */
    private void addStaticFiles(ZipOutputStream zip) throws IOException {
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        String base = resolver.getResource("classpath:static/").getURL().toString();
        for (Resource file : resolver.getResources("classpath:static/**")) {
            String url = file.getURL().toString();
            if (!file.isReadable() || !url.startsWith(base) || url.endsWith("/")) {
                continue; // a directory
            }
            String path = url.substring(base.length()); // e.g. css/style.css
            zip.putNextEntry(new ZipEntry(path));
            try (InputStream in = file.getInputStream()) {
                in.transferTo(zip);
            }
            zip.closeEntry();
        }
    }

    private static void addText(ZipOutputStream zip, String path, String text) throws IOException {
        zip.putNextEntry(new ZipEntry(path));
        zip.write(text.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
