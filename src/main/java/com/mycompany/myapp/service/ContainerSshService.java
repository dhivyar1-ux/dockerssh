package com.mycompany.myapp.service;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.command.CreateContainerResponse;
import com.github.dockerjava.api.model.ExposedPort;
import com.github.dockerjava.api.model.HostConfig;
import com.github.dockerjava.api.model.PortBinding;
import com.github.dockerjava.api.model.Ports;
import com.jcraft.jsch.*;
import java.io.*;
import java.util.Properties;
import org.springframework.stereotype.Service;

@Service
public class ContainerSshService {

    private final DockerClient dockerClient;
    private String containerId;

    public ContainerSshService(DockerClient dockerClient) {
        this.dockerClient = dockerClient;
    }

    public String createAndOpen(String ip, Integer port, String username, String password, String command, String authType, String key)
        throws Exception {
        if (key.equals("")) {
            dockerClient
                .listContainersCmd()
                .withShowAll(true)
                .exec()
                .stream()
                .filter(c -> java.util.Arrays.toString(c.getPorts()).contains(String.valueOf(port)))
                .forEach(c -> dockerClient.removeContainerCmd(c.getId()).withForce(true).exec());

            String formattedCmd = String.format(
                "apk add --no-cache openssh-server && " +
                "ssh-keygen -A && " + // Generate Host Keys (for server identity)
                "mkdir -p /root/.ssh && " +
                // Generate the User Key Pair (The key the human user will use)
                "ssh-keygen -m PEM -t rsa -b 2048 -f /root/.ssh/id_rsa -N '' && " +
                "cp /root/.ssh/id_rsa.pub /root/.ssh/authorized_keys && " +
                "chmod 700 /root/.ssh && " +
                "chmod 600 /root/.ssh/authorized_keys && " +
                "echo '%s:%s' | chpasswd && " +
                "/usr/sbin/sshd -D -o PermitRootLogin=yes -o PasswordAuthentication=yes",
                username,
                password
            );

            // 1. Create and Start the Alpine SSH Container
            // Note: Using a pre-configured image or one that runs the setup commands
            ExposedPort tcp22 = ExposedPort.tcp(22);
            Ports portBindings = new Ports();
            portBindings.bind(tcp22, Ports.Binding.bindPort(port)); // Map 2222 -> 22

            CreateContainerResponse container = dockerClient
                .createContainerCmd("alpine")
                .withHostConfig(new HostConfig().withPortBindings(portBindings))
                .withCmd("sh", "-c", formattedCmd)
                .exec();

            this.containerId = container.getId();
            dockerClient.startContainerCmd(this.containerId).exec();

            // Give the container a moment to start the SSH service
            Thread.sleep(5000);

            try {
                // 2. Use JSch to connect to the container we just started
                if (authType.equals("PASSWORD")) {
                    openSystemTerminalWithPassword(this.containerId, port, username, password);
                    return "Success with password";
                } else {
                    // 3. FETCH: Connect via password briefly to get the Private Key from inside
                    String privateKeyFromContainer = fetchPrivateKeyUsingPassword(ip, port, username, password);
                    System.out.println("Fetched Private Key from Container successfully." + privateKeyFromContainer);
                    return privateKeyFromContainer;
                }
            } catch (Exception e) {
                dockerClient.removeContainerCmd(this.containerId).withForce(true).exec();
                throw e;
            }
        } else {
            try {
                openSystemTerminalwithKey(this.containerId, port, key);
                return "Success with key";
            } finally {
                // Now that the key-based command is done, you should find a way to
                // identify and stop the container (e.g., by port or label)
                stopContainerByPort(port);
            }
        }
    }

    public String createAndExecute(String ip, Integer port, String username, String password, String command, String authType, String key)
        throws Exception {
        if (key.equals("")) {
            String formattedCmd = String.format(
                "apk add --no-cache openssh-server && " +
                "ssh-keygen -A && " + // Generate Host Keys (for server identity)
                "mkdir -p /root/.ssh && " +
                // Generate the User Key Pair (The key the human user will use)
                "ssh-keygen -m PEM -t rsa -b 2048 -f /root/.ssh/id_rsa -N '' && " +
                "cp /root/.ssh/id_rsa.pub /root/.ssh/authorized_keys && " +
                "chmod 700 /root/.ssh && " +
                "chmod 600 /root/.ssh/authorized_keys && " +
                "echo '%s:%s' | chpasswd && " +
                "/usr/sbin/sshd -D -o PermitRootLogin=yes -o PasswordAuthentication=yes",
                username,
                password
            );

            // 1. Create and Start the Alpine SSH Container
            // Note: Using a pre-configured image or one that runs the setup commands
            ExposedPort tcp22 = ExposedPort.tcp(22);
            Ports portBindings = new Ports();
            portBindings.bind(tcp22, Ports.Binding.bindPort(port)); // Map 2222 -> 22

            CreateContainerResponse container = dockerClient
                .createContainerCmd("alpine")
                .withHostConfig(new HostConfig().withPortBindings(portBindings))
                .withCmd("sh", "-c", formattedCmd)
                .exec();

            this.containerId = container.getId();
            dockerClient.startContainerCmd(this.containerId).exec();

            // Give the container a moment to start the SSH service
            Thread.sleep(10000);

            try {
                // 2. Use JSch to connect to the container we just started
                if (authType.equals("PASSWORD")) {
                    String result = connectUsingPass(ip, port, username, password, command);
                    dockerClient.removeContainerCmd(this.containerId).withForce(true).exec();
                    return result;
                } else {
                    // 3. FETCH: Connect via password briefly to get the Private Key from inside
                    String privateKeyFromContainer = fetchPrivateKeyUsingPassword(ip, port, username, password);
                    System.out.println("Fetched Private Key from Container successfully." + privateKeyFromContainer);
                    return privateKeyFromContainer;
                }
            } catch (Exception e) {
                dockerClient.removeContainerCmd(this.containerId).withForce(true).exec();
                throw e;
            }
        } else {
            try {
                // 4. USE KEY: Now connect using the key we just fetched
                return connectUsingKey(ip, port, username, key, command);
            } catch (Exception e) {
                dockerClient.removeContainerCmd(this.containerId).withForce(true).exec();
                throw e;
            }
        }
    }

    private String connectUsingPass(String ip, int port, String user, String pass, String command) throws Exception {
        JSch jsch = new JSch();
        Session session = jsch.getSession(user, ip, port);
        session.setPassword(pass);

        Properties config = new Properties();
        config.put("StrictHostKeyChecking", "no");
        session.setConfig(config);
        session.connect(10000);

        ChannelExec channel = (ChannelExec) session.openChannel("exec");
        channel.setCommand(command);

        InputStream in = channel.getInputStream();
        channel.connect();

        String output = new BufferedReader(new InputStreamReader(in)).lines().reduce("", (a, b) -> a + b + "\n");

        channel.disconnect();
        session.disconnect();
        return output;
    }

    private String fetchPrivateKeyUsingPassword(String ip, int port, String user, String pass) throws Exception {
        JSch jsch = new JSch();
        Session session = jsch.getSession(user, ip, port);
        session.setPassword(pass);
        session.setConfig("StrictHostKeyChecking", "no");
        session.connect(5000);

        ChannelExec channel = (ChannelExec) session.openChannel("exec");
        channel.setCommand("cat /root/.ssh/id_rsa"); // Get the private key generated by the container

        InputStream in = channel.getInputStream();
        channel.connect();
        String privateKey = new BufferedReader(new InputStreamReader(in)).lines().reduce("", (a, b) -> a + b + "\n");

        channel.disconnect();
        session.disconnect();
        return privateKey;
    }

    private String connectUsingKey(String ip, int port, String user, String privateKey, String command) throws Exception {
        JSch jsch = new JSch();

        // SANITIZE THE KEY:
        // 1. Remove existing headers if they were accidentally included in the middle
        // 2. Remove all whitespace
        String cleanKey = privateKey
            .replace("-----BEGIN RSA PRIVATE KEY-----", "")
            .replace("-----END RSA PRIVATE KEY-----", "")
            .replaceAll("\\s", ""); // Remove all spaces and existing newlines

        // 3. Reconstruct with proper PEM formatting (newlines every 64 characters)
        StringBuilder formattedKey = new StringBuilder();
        formattedKey.append("-----BEGIN RSA PRIVATE KEY-----\n");

        for (int i = 0; i < cleanKey.length(); i += 64) {
            int end = Math.min(i + 64, cleanKey.length());
            formattedKey.append(cleanKey, i, end).append("\n");
        }

        formattedKey.append("-----END RSA PRIVATE KEY-----\n");

        // Convert the string key we fetched into an identity JSch can use
        jsch.addIdentity("container-generated-key", formattedKey.toString().getBytes(), null, null);

        Session session = jsch.getSession(user, ip, port);
        session.setConfig("StrictHostKeyChecking", "no");
        session.connect(10000);

        ChannelExec channel = (ChannelExec) session.openChannel("exec");
        channel.setCommand(command);

        InputStream in = channel.getInputStream();
        channel.connect();
        String output = new BufferedReader(new InputStreamReader(in)).lines().reduce("", (a, b) -> a + b + "\n");

        channel.disconnect();
        session.disconnect();
        return output;
    }

    private void stopContainerByPort(int port) {
        dockerClient
            .listContainersCmd()
            .withStatusFilter(java.util.Collections.singleton("running"))
            .exec()
            .stream()
            .filter(c -> java.util.Arrays.toString(c.getPorts()).contains(String.valueOf(port)))
            .forEach(c -> dockerClient.removeContainerCmd(c.getId()).withForce(true).exec());
    }

    public void openSystemTerminalWithPassword(String containerId, int port, String username, String password) throws Exception {
        String os = System.getProperty("os.name").toLowerCase();
        ProcessBuilder pb;

        if (os.contains("win")) {
            // 1. Define the absolute path (Adjust this to your actual PuTTY folder)
            String plinkPath = "C:\\Program Files\\PuTTY\\plink.exe";

            // 4. THE FIX: Pass the command string as ONE argument after the title
            //pb = new ProcessBuilder("cmd.exe", "/c", "start", "", "cmd.exe", "/k", internalCmd);
            String internalCmd = String.format(
                "echo y | \"%s\" -ssh -no-antispoof %s@127.0.0.1 -P %d -pw %s",
                plinkPath,
                username,
                port,
                password
            );
            pb = new ProcessBuilder("cmd.exe", "/c", "start", "", "cmd.exe", "/k", internalCmd);
        } else {
            String shellCmd = String.format("sshpass -p '%s' ssh -o StrictHostKeyChecking=no %s@127.0.0.1 -p %d", password, username, port);
            pb = new ProcessBuilder("x-terminal-emulator", "-e", "sh", "-c", shellCmd);
        }

        //Thread.sleep(5000);
        // 2. Start the process
        Process terminalProcess = pb.start();
        /*// 3. Cleanup Thread
    new Thread(() -> {
        try {
            terminalProcess.waitFor();
            Thread.sleep(1000);
            // Once the terminal is closed, remove the container
            dockerClient.removeContainerCmd(containerId).withForce(true).exec();
            System.out.println("Terminal closed. Container " + containerId + " removed.");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }).start();*/
    }

    public void openSystemTerminalwithKey(String containerId, int port, String privateKeyContent) throws Exception {
        // 1. Save the key to a temporary file
        File keyFile = File.createTempFile("ssh_key_", ".pem");
        try (FileWriter writer = new FileWriter(keyFile)) {
            writer.write(privateKeyContent);
        }

        // Set strictly required permissions for SSH (600)
        keyFile.setReadable(false, false);
        keyFile.setReadable(true, true);
        keyFile.setWritable(false, false);
        keyFile.setWritable(true, true);

        String os = System.getProperty("os.name").toLowerCase();
        String[] command;

        if (os.contains("win")) {
            // Windows: Launch PowerShell in a new window
            command = new String[] {
                "cmd.exe",
                "/c",
                "start",
                "powershell.exe",
                "-NoExit",
                String.format("ssh -o StrictHostKeyChecking=no -i %s root@127.0.0.1 -p %d", keyFile.getAbsolutePath(), port),
            };
        } else {
            // Linux/Mac: Launch default terminal
            command = new String[] {
                "x-terminal-emulator",
                "-e",
                String.format("ssh -o StrictHostKeyChecking=no -i %s root@127.0.0.1 -p %d", keyFile.getAbsolutePath(), port),
            };
        }

        // 2. Start the Terminal Process
        Process terminalProcess = Runtime.getRuntime().exec(command);

        // 3. Start a Background Thread to Watch for Exit
        new Thread(() -> {
            try {
                // Wait for the user to close the terminal window
                terminalProcess.waitFor();

                // Allow a small buffer for the terminal to release the file handle
                Thread.sleep(2000);

                // 4. CLEANUP
                if (keyFile.exists()) {
                    keyFile.delete();
                    System.out.println("Temporary key file deleted.");
                }

                // Optionally stop the container now that the user is done
                dockerClient.removeContainerCmd(containerId).withForce(true).exec();
                System.out.println("Container " + containerId + " stopped and removed.");
            } catch (Exception e) {
                System.err.println("Cleanup failed: " + e.getMessage());
            }
        }).start();
    }
}
