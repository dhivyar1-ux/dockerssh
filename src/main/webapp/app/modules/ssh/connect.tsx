import React, { useState } from 'react';
import axios from 'axios';

export const SshConnect = () => {
  const [creds, setCreds] = useState({
    ip: '127.0.0.1',
    port: '2222',
    username: 'root',
    password: 'root123',
    key: '',
    command: 'ls -la /',
    authType: 'PASSWORD',
  });
  const [loading, setLoading] = useState(false);
  const [output, setOutput] = useState('');

  const handleConnect = async () => {
    setLoading(true);
    setOutput('Processing command...');
    try {
      const response = await axios.post('api/ssh-connectssh', creds);
      setOutput(response.data);
    } catch (err) {
      setOutput('Error: ' + (err.response?.data || 'Failed to execute command'));
    }
    setLoading(false);
  };

  const handleOpenTerm = async () => {
    const response = await axios.post('api/ssh-connectterm', creds);
  };

  return (
    <div className="container mt-4" style={{ maxWidth: '800px' }}>
      <h3 className="mb-4">SSH Command Executor</h3>
      <div className="card p-4 shadow-sm border-0">
        {/* 1. IP Address */}
        <div className="mb-3">
          <label className="form-label fw-bold">IP Address</label>
          <input className="form-control" value={creds.ip} onChange={e => setCreds({ ...creds, ip: e.target.value })} />
        </div>

        {/* 2. Port */}
        <div className="mb-3">
          <label className="form-label fw-bold">Port</label>
          <input className="form-control" value={creds.port} onChange={e => setCreds({ ...creds, port: e.target.value })} />
        </div>

        {/* 3. Username */}
        <div className="mb-3">
          <label className="form-label fw-bold">Username</label>
          <input className="form-control" value={creds.username} onChange={e => setCreds({ ...creds, username: e.target.value })} />
        </div>

        {/* 4. Auth Type */}
        <div className="mb-3">
          <label className="form-label fw-bold">Auth Type</label>
          <select className="form-select" onChange={e => setCreds({ ...creds, authType: e.target.value, key: '', password: '' })}>
            <option value="PASSWORD">Password</option>
            <option value="KEY">SSHKey</option>
          </select>
        </div>

        {/* 5. Password */}
        {creds.authType === 'PASSWORD' && (
          <div className="mb-3">
            <label className="form-label fw-bold">Password</label>
            <input
              className="form-control"
              type="password"
              value={creds.password}
              onChange={e => setCreds({ ...creds, password: e.target.value })}
            />
          </div>
        )}

        {/* 5. Key */}
        {creds.authType === 'KEY' && (
          <div>
            <div className="mb-3">
              <label className="form-label fw-bold">Key</label>
              <input className="form-control" onChange={e => setCreds({ ...creds, key: e.target.value })} />
            </div>

            <div className="d-grid">
              <button className="btn btn-primary btn-lg" onClick={handleConnect} disabled={loading || !creds.ip}>
                Get Key
              </button>
            </div>
          </div>
        )}

        {/* 6. Command */}
        <div className="mb-4">
          <label className="form-label fw-bold">Command</label>
          <input className="form-control" value={creds.command} onChange={e => setCreds({ ...creds, command: e.target.value })} />
        </div>

        {/* 7. Run SSH Button */}
        <div className="d-grid">
          <button className="btn btn-primary btn-lg" onClick={handleConnect} disabled={loading || !creds.ip}>
            {loading ? (
              <span>
                <span className="spinner-border spinner-border-sm me-2"></span>
                Executing...
              </span>
            ) : (
              'Run Command'
            )}
          </button>
        </div>

        {/* 7. Open Terminal Button */}
        <div className="d-grid">
          <button className="btn btn-primary btn-lg" onClick={handleOpenTerm} disabled={loading || !creds.ip}>
            Open Terminal
          </button>
        </div>

        {/* 8. Terminal Output */}
        <div className="mt-4">
          <label className="form-label fw-bold">Terminal Output</label>
          <div className="position-relative">
            <textarea
              className="form-control bg-dark text-success font-monospace p-3"
              style={{
                fontSize: '0.9rem',
                border: '1px solid #333',
                lineHeight: '1.5',
                borderRadius: '8px',
              }}
              rows={12}
              value={output}
              readOnly
            />
            <button className="btn btn-sm btn-outline-secondary position-absolute top-0 end-0 m-2" onClick={() => setOutput('')}>
              Clear
            </button>
          </div>
        </div>
      </div>
    </div>
  );
};
