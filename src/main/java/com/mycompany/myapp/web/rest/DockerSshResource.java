package com.mycompany.myapp.web.rest;

import com.mycompany.myapp.service.ContainerSshService;
import com.mycompany.myapp.web.rest.vm.SshVM;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class DockerSshResource {

    private final ContainerSshService sshService;

    public DockerSshResource(ContainerSshService sshService) {
        this.sshService = sshService;
    }

    @PostMapping("/ssh-connectssh")
    public ResponseEntity<String> connectssh(@RequestBody SshVM vm) {
        try {
            String sshOutput = sshService.createAndExecute(
                vm.getIp(),
                Integer.parseInt(vm.getPort()),
                vm.getUsername(),
                vm.getPassword(),
                vm.getCommand(),
                vm.getAuthType(),
                vm.getKey()
            );
            return ResponseEntity.ok(sshOutput);
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body("Internal Error: " + e.getMessage());
        }
    }

    @PostMapping("/ssh-connectterm")
    public ResponseEntity<String> openssh(@RequestBody SshVM vm) {
        try {
            String sshOutput = sshService.createAndOpen(
                vm.getIp(),
                Integer.parseInt(vm.getPort()),
                vm.getUsername(),
                vm.getPassword(),
                vm.getCommand(),
                vm.getAuthType(),
                vm.getKey()
            );
            return ResponseEntity.ok(sshOutput);
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body("Internal Error: " + e.getMessage());
        }
    }
}
