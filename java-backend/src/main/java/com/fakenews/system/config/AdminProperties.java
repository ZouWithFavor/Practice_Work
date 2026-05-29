package com.fakenews.system.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

@Component
@Validated
@ConfigurationProperties(prefix = "admin")
public class AdminProperties {

    private final BootstrapAdmin bootstrapAdmin = new BootstrapAdmin();
    private final Training training = new Training();

    public BootstrapAdmin getBootstrapAdmin() {
        return bootstrapAdmin;
    }

    public Training getTraining() {
        return training;
    }

    public static class BootstrapAdmin {

        private boolean enabled = true;
        private String username = "admin";
        private String password = "Admin123456";
        private String realName = "System Administrator";

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }

        public String getRealName() {
            return realName;
        }

        public void setRealName(String realName) {
            this.realName = realName;
        }
    }

    public static class Training {

        private String projectRoot = ".";
        private String pythonExecutable = ".venv/Scripts/python.exe";
        private String checkpointBaseDir = "checkpoints/admin-jobs";
        private String artifactBaseDir = "artifacts/admin-trained";
        private String reportBaseDir = "reports/admin-jobs";
        private int defaultEpochs = 20;
        private int defaultMinDiffusionSize = 3;

        public String getProjectRoot() {
            return projectRoot;
        }

        public void setProjectRoot(String projectRoot) {
            this.projectRoot = projectRoot;
        }

        public String getPythonExecutable() {
            return pythonExecutable;
        }

        public void setPythonExecutable(String pythonExecutable) {
            this.pythonExecutable = pythonExecutable;
        }

        public String getCheckpointBaseDir() {
            return checkpointBaseDir;
        }

        public void setCheckpointBaseDir(String checkpointBaseDir) {
            this.checkpointBaseDir = checkpointBaseDir;
        }

        public String getArtifactBaseDir() {
            return artifactBaseDir;
        }

        public void setArtifactBaseDir(String artifactBaseDir) {
            this.artifactBaseDir = artifactBaseDir;
        }

        public String getReportBaseDir() {
            return reportBaseDir;
        }

        public void setReportBaseDir(String reportBaseDir) {
            this.reportBaseDir = reportBaseDir;
        }

        public int getDefaultEpochs() {
            return defaultEpochs;
        }

        public void setDefaultEpochs(int defaultEpochs) {
            this.defaultEpochs = defaultEpochs;
        }

        public int getDefaultMinDiffusionSize() {
            return defaultMinDiffusionSize;
        }

        public void setDefaultMinDiffusionSize(int defaultMinDiffusionSize) {
            this.defaultMinDiffusionSize = defaultMinDiffusionSize;
        }
    }
}
