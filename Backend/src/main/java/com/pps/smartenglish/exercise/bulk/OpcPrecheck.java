package com.pps.smartenglish.exercise.bulk;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import org.apache.commons.compress.archivers.zip.ZipArchiveInputStream;
import org.apache.poi.openxml4j.exceptions.InvalidFormatException;
import org.apache.poi.openxml4j.opc.ContentTypes;
import org.apache.poi.openxml4j.opc.PackagePartName;
import org.apache.poi.openxml4j.opc.PackagingURIHelper;
import org.apache.poi.openxml4j.opc.internal.ZipHelper;

/**
 * OPCPackage.open dựng DOM cho [Content_Types].xml, các .rels và core properties trước mọi kiểm tra của ta (cả xlsx lẫn docx),
 * nên đọc zip thô và chặn cỡ các phần đó trước. Đếm byte đọc thật, không tin cỡ khai trong zip.
 */
final class OpcPrecheck {

    private static final String CONTENT_TYPES = "[Content_Types].xml";
    /** Tổng cỡ giải nén: DOM tốn vài chục lần cỡ file. */
    private static final long MAX_MANIFEST_BYTES = 1_048_576;
    private static final long MAX_CORE_BYTES = 65_536;

    private OpcPrecheck() {}

    private record Entry(PackagePartName name, long size) {}

    static void check(byte[] data, ImportProperties props) throws Exception {
        // như luật tỷ lệ nén của POI, tính trên cả gói: nhiều phần nhỏ cộng lại cũng không giải nén quá mức
        long left = Math.max(props.maxEntryBytes(), (long) (data.length / props.minInflateRatio()));
        var coreNames = new HashSet<PackagePartName>();
        var coreExtensions = new HashSet<String>();
        List<Entry> entries = new ArrayList<>();
        long manifests = 0;
        try (var zip = new ZipArchiveInputStream(new ByteArrayInputStream(data))) {
            for (var e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) {
                if (e.isDirectory()) {
                    continue;
                }
                if (CONTENT_TYPES.equalsIgnoreCase(e.getName())) {
                    var bytes = new ByteArrayOutputStream();
                    manifests += read(zip, MAX_MANIFEST_BYTES - manifests, bytes);
                    coreParts(bytes.toByteArray(), coreNames, coreExtensions);
                } else if (e.getName().toLowerCase(Locale.ROOT).endsWith(".rels")) {
                    manifests += read(zip, MAX_MANIFEST_BYTES - manifests, null);
                } else {
                    long size = read(zip, Math.min(left, props.maxEntryBytes()), null);
                    left -= size;
                    try {
                        entries.add(new Entry(PackagingURIHelper.createPartName(ZipHelper.getOPCNameFromZipItemName(e.getName())), size));
                    } catch (InvalidFormatException | IllegalArgumentException ignored) {
                        // tên không phải phần OPC (ví dụ [trash]/ của Office): POI cũng bỏ qua
                    }
                }
            }
        }
        long core = 0;
        for (var entry : entries) {
            if (coreNames.contains(entry.name())
                    || coreExtensions.contains(entry.name().getExtension().toLowerCase(Locale.ROOT))) {
                core += entry.size();
            }
        }
        if (core > MAX_CORE_BYTES) {
            throw OfficeImportFile.invalid();
        }
    }

    private static long read(InputStream in, long max, ByteArrayOutputStream keep) throws IOException {
        var buffer = new byte[8192];
        long total = 0;
        for (int n = in.read(buffer); n >= 0; n = in.read(buffer)) {
            total += n;
            if (total > max) {
                throw OfficeImportFile.invalid();
            }
            if (keep != null) {
                keep.write(buffer, 0, n);
            }
        }
        return total;
    }

    /** Phần core properties khai theo tên (Override) hoặc theo đuôi (Default). */
    private static void coreParts(byte[] xml, Set<PackagePartName> names, Set<String> extensions) throws Exception {
        var factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        var reader = factory.createXMLStreamReader(new ByteArrayInputStream(xml));
        while (reader.hasNext()) {
            int event = reader.next();
            if (event == XMLStreamConstants.DTD) {
                throw OfficeImportFile.invalid();
            }
            if (event != XMLStreamConstants.START_ELEMENT) {
                continue;
            }
            Map<String, String> attributes = new HashMap<>();
            for (int i = 0; i < reader.getAttributeCount(); i++) {
                attributes.put(reader.getAttributeLocalName(i), reader.getAttributeValue(i));
            }
            if (!ContentTypes.CORE_PROPERTIES_PART.equalsIgnoreCase(attributes.getOrDefault("ContentType", "").strip())) {
                continue;
            }
            if (attributes.containsKey("PartName")) {
                names.add(PackagingURIHelper.createPartName(new URI(attributes.get("PartName"))));
            }
            if (attributes.containsKey("Extension")) {
                extensions.add(attributes.get("Extension").toLowerCase(Locale.ROOT));
            }
        }
    }
}
