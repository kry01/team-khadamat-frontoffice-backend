package ma.gov.finances.fos.backendprestation.service;

import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import ma.gov.finances.fos.backendprestation.exception.ElementNotFoundException;
import ma.gov.finances.fos.backendprestation.model.TemplatePrestation;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;

@Service
@Transactional
@Slf4j
public class TemplateImageService {

    @Setter
    @Value("${max-file-size}")
    private Long maxFileSize;

    @Setter
    @Value("${file.storage.path}")
    private String fileDirectory;

    private final TemplateService templateSrevice;

    @Value("${ip-address}")
    private String ipAddress;

    public TemplateImageService(TemplateService templateSrevice) {
        this.templateSrevice = templateSrevice;
    }


    public String uploadTemplateImage(Long id, MultipartFile file) throws IOException, ElementNotFoundException {
        if (file.getSize() > maxFileSize) {
            throw new IllegalArgumentException("File size exceeds the maximum allowed size");
        }

        TemplatePrestation template = templateSrevice.getTemplateById(id);
        String originalfile_name = file.getOriginalFilename();
        assert originalfile_name != null;
        String extension = originalfile_name.substring(originalfile_name.lastIndexOf('.') + 1);

        String oldFile = template.getImage();
        if (oldFile != null) {
            deleteTemplateImage(id);
        }

        String newfile_name = UUID.randomUUID() + "." + extension;
        String filePath = fileDirectory + "/" + newfile_name;

        template.setImage(newfile_name);
        templateSrevice.updateTemplate(id, template);

        try {
            file.transferTo(new File(filePath));
        } catch (IOException e) {
            throw new RuntimeException("Failed to save LOGO", e);
        }

        return "Logo uploaded successfully";
    }

    public String deleteTemplateImage(long id) throws IOException, ElementNotFoundException {
        TemplatePrestation templatePrestation = templateSrevice.getTemplateById(id);
        String file_name = templatePrestation.getImage();

        if (file_name == null) {
            throw new FileNotFoundException("No file found for template: " + id);
        }

        String filePath = getFilePath(file_name);
        deleteFile(filePath);

        templatePrestation.setImage(null);
        templateSrevice.updateTemplate(id, templatePrestation);

        return "Template file deleted successfully";
    }

    private String getFilePath(String file_name) {
        return fileDirectory + "/" + file_name;
    }

    private void deleteFile(String filePath) throws IOException {
        Path path = Paths.get(filePath);
        Files.deleteIfExists(path);
    }

    public byte[] downloadTemplateImage(Long id) throws IOException, ElementNotFoundException {
        TemplatePrestation templatePrestation= templateSrevice.getTemplateById(id);
        String file_name = templatePrestation.getImage();
        if (file_name == null || file_name.isEmpty()) {
            throw new FileNotFoundException("No file found for template: " + id);
        }

        String filePath = fileDirectory + "/" + file_name;
        File file = new File(filePath);

        if (file.exists()) {
            try (FileInputStream fileInputStream = new FileInputStream(file)) {
                return fileInputStream.readAllBytes();
            }
        } else {
            throw new FileNotFoundException("Template Image not found for template: " + id);
        }
    }

    public String getFileUrl(Long id) throws FileNotFoundException, ElementNotFoundException {
        TemplatePrestation template = templateSrevice.getTemplateById(id);
        String file_name = template.getImage();
        if (file_name == null) {
            throw new FileNotFoundException("Fichier introuvable pour template: " + id);
        }
        return ipAddress + file_name ;
    }
}