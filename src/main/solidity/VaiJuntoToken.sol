// SPDX-License-Identifier: MIT
pragma solidity ^0.8.20;

import "../../../blockchain/lib/openzeppelin/contracts/token/ERC20/ERC20.sol";

contract VaiJuntoToken is ERC20 {

    // Endereços das empresas autorizadas a sendCredits créditos
    mapping(address => bool) public empresas;

    event CreditoEmitido(address indexed empresa, address indexed para, uint256 valor);

    constructor(address[] memory _empresas) ERC20("VaiJunto", "VJT") {
        for (uint256 i = 0; i < _empresas.length; i++) {
            empresas[_empresas[i]] = true;
        }
    }

    // 1 token = 100 unidades (centavos)
    function decimals() public pure override returns (uint8) {
        return 2;
    }

    function emitir(address para, uint256 valor) external {
        require(empresas[msg.sender], "apenas empresa do consorcio");
        _mint(para, valor);
        emit CreditoEmitido(msg.sender, para, valor);
    }
}