package com.rescue.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;

public final class XlsxExport {
    private static final String SS="http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    private static final String REL="http://schemas.openxmlformats.org/officeDocument/2006/relationships";
    private static final String PKG="http://schemas.openxmlformats.org/package/2006/relationships";

    private XlsxExport() {}

    public static byte[] export(OperationsReports.Report report) throws IOException,XMLStreamException {
        var bytes=new ByteArrayOutputStream();
        try (var zip=new ZipOutputStream(bytes)) {
            entry(zip,"[Content_Types].xml","""
                <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                  <Default Extension="xml" ContentType="application/xml"/>
                  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
                  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
                </Types>
                """);
            entry(zip,"_rels/.rels",relationships("officeDocument","xl/workbook.xml"));
            entry(zip,"xl/_rels/workbook.xml.rels",relationships("worksheet","worksheets/sheet1.xml"));
            entry(zip,"xl/workbook.xml","<workbook xmlns=\""+SS+"\" xmlns:r=\""+REL+"\"><sheets>"
                +"<sheet name=\"报表\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>");
            zip.putNextEntry(new ZipEntry("xl/worksheets/sheet1.xml"));
            var xml=XMLOutputFactory.newFactory().createXMLStreamWriter(zip,"UTF-8");
            xml.writeStartDocument("UTF-8","1.0");
            xml.writeStartElement("worksheet");
            xml.writeDefaultNamespace(SS);
            xml.writeStartElement("sheetData");
            row(xml,List.of(report.title(),report.from().toString(),report.through().toString()));
            row(xml,report.columns().stream().map(OperationsReports.Column::label).toList());
            for (var item : report.rows()) {
                row(xml,report.columns().stream().map(column -> item.get(column.key())).toList());
            }
            xml.writeEndElement();
            xml.writeEndElement();
            xml.writeEndDocument();
            xml.flush();
            zip.closeEntry();
        }
        return bytes.toByteArray();
    }

    private static String relationships(String type,String path) {
        return "<Relationships xmlns=\""+PKG+"\"><Relationship Id=\"rId1\" Type=\""+REL+"/"+type
            +"\" Target=\""+path+"\"/></Relationships>";
    }

    private static void entry(ZipOutputStream zip,String name,String value) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(value.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static void row(XMLStreamWriter xml,List<?> values) throws XMLStreamException {
        xml.writeStartElement("row");
        for (Object value : values) {
            xml.writeStartElement("c");
            if (value instanceof Number) {
                xml.writeStartElement("v");
                xml.writeCharacters(value.toString());
                xml.writeEndElement();
            } else if (value != null) {
                xml.writeAttribute("t","inlineStr");
                xml.writeStartElement("is");
                xml.writeStartElement("t");
                xml.writeAttribute("xml", "http://www.w3.org/XML/1998/namespace", "space","preserve");
                xml.writeCharacters(value.toString().replaceAll("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F]",""));
                xml.writeEndElement();
                xml.writeEndElement();
            }
            xml.writeEndElement();
        }
        xml.writeEndElement();
    }
}
