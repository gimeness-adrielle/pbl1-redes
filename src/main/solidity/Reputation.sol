// SPDX-License-Identifier: MIT
pragma solidity ^0.8.20;

contract Reputation {

    enum Type {
        RATING,              // Rating (1 to 5).
        LATE_CANCELLATION,   // Cancellation made past the established deadline.
        NOT_CONFIRMED,       // Passenger did not confirm presence within the deadline.
        REPORT               // Report made by a passenger or driver after the trip.
    }

    struct Record {
        Type incidentType;   // Identify which incident occurred
        address author;      // Address of who made the rating or report
        uint8 code;          // RATING: grade (1 to 5) | REPORT: category (1 to 4)
        bytes32 reservationId;
        uint64 date;         // Timestamp of when the record was created
        string description;  // Supplementary text, used in the reports
    }

    address public immutable deployer;
    address public payment;

    // ----------- Storage ----------
    mapping(address => Record[]) private records;
    mapping(address => mapping(uint8 => uint256)) public counter;   // user => type => quantity
    mapping(address => uint256) public sumGrades;                    // average = sumGrades / counter[RATING]

    // ----------- Events ----------
    event Registered(address indexed user, Type indexed incidentType, address indexed author,
        bytes32 reservationId, uint8 code);

    // ----------- Config ----------
    constructor() {
        deployer = msg.sender;
    }

    function configPayment(address _payment) external {
        require(msg.sender == deployer, "Apenas quem implantou pode configurar.");
        require(payment == address(0), "Ja esta configurado.");
        require(_payment != address(0), "Endereco invalido do contrato Payment.");
        payment = _payment;
    }

    /// Register a new record in the user's history. Only the Payment contract can call this function.
    function register(address user, Type incidentType, address author, uint8 code,
        bytes32 reservationId, string calldata description) external {
        require(msg.sender == payment, "Apenas o contrato Payment pode registrar.");

        if (incidentType == Type.RATING) {
            require(code >= 1 && code <= 5, "Nota invalida.");
            sumGrades[user] += code;
        } else if (incidentType == Type.REPORT) {
            require(code >= 1 && code <= 4, "Categoria invalida");
            require(bytes(description).length <= 280, "Descricao longa demais");
        }

        Record storage newRecord = records[user].push();
        newRecord.incidentType = incidentType;
        newRecord.author = author;
        newRecord.code = code;
        newRecord.reservationId = reservationId;
        newRecord.date = uint64(block.timestamp);
        newRecord.description = description;

        counter[user][uint8(incidentType)] += 1;
        emit Registered(user, incidentType, author, reservationId, code);
    }

    /// Indicates how many occurrences exist in a given user's history.
    function totalRecords(address user) external view returns (uint256) {
        return records[user].length;
    }

    /// Consult a specific entry from the history.
    function record(address user, uint256 recordIdx) external view
    returns (uint8 incidentType, address author, uint8 code, bytes32 reservationId,
        uint64 date, string memory description)
    {
        Record storage r = records[user][recordIdx];
        return (uint8(r.incidentType), r.author, r.code, r.reservationId, r.date, r.description);
    }
}